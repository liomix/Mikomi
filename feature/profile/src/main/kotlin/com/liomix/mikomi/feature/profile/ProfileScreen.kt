package com.liomix.mikomi.feature.profile

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.EmptyState
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.core.layout.shell.BlurredTopBar
import com.liomix.mikomi.feature.profile.share.ProfileHeader
import com.liomix.mikomi.feature.profile.share.ProfileHeaderDefaults
import com.liomix.mikomi.feature.profile.share.ProfileTabBar
import com.liomix.mikomi.feature.profile.share.ProfileTopActions
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/** 短内容也要能滚完整个头部（与 BaseScreen 的过度滚动留白同一思路） */
private val OverscrollSlop = 1.dp

/**
 * 「我的」：按 Telegram 13.4.6 本人资料页的特殊页结构实现，不走 `BaseScreen`：
 * 滚动区铺满整屏，正文从毛玻璃顶栏下面滚过，头部（头像/昵称/简介）是固定浮层，滚动区顶部用
 * [ProfileHeaderDefaults.ContentTop]（动作栏 + 可折叠头 = 224dp）让出展开态头部。
 *
 * 页面内容：
 * - 顶栏：左上主题色板裸图标、右上设置齿轮裸图标；
 * - 头部：[ProfileHeader] 按滚动进度把头像融进前摄挖孔，昵称「Liomix」与简介
 *   「Mikomi真好用」同步上移到动作栏居中区并保持显示；
 * - 内容：固定两条标签「历史 / 收藏」，下方是各自空态。
 *
 * ## 头部吸附锚点（对应 Telegram `settleHeader` 的无操作行分支）
 * 没有操作按钮行，头部只有两个稳定锚点：**0 全展开** 与 **[ProfileHeaderDefaults.CollapseHeight] 收起**。
 * 松手/惯性停在两者之间时，用 `EASE_OUT_QUINT` 曲线吸附：
 * - 上甩够快（速度低于 [ProfileHeaderDefaults.CollapseFlingVelocity]）或已经拉过一半
 *   （头像已经进到挖孔一半以上）→ 吸到收起锚点，不会白白弹回；
 * - 下甩够快（速度高于 [ProfileHeaderDefaults.ExpandFlingVelocity]）或还没过一半 → 弹回展开锚点。
 * 越过收起锚点进入正文后不再干预滚动。
 *
 * `onAnimeClick` 还没接上（收藏列表未做），先留着签名维持导航契约。
 */
@Composable
fun ProfileScreen(
    onAnimeClick: (String) -> Unit,
    onOpenTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val collapsePx = with(density) { ProfileHeaderDefaults.CollapseHeight.roundToPx() }
    // 顶栏只在「有东西滚进下面」时才显形：展开态与刚好收起（首行还贴着栏底外侧）都是 0，
    // 整条透明、和页面底色没有色差；首行一越过栏底（进到顶栏里面）就立刻给满强度，不设渐入。
    val barAlpha: () -> Float = {
        if (scrollState.value > collapsePx) 1f else 0f
    }
    val scope = rememberCoroutineScope()
    // 吸附动画进行中：防止 onPreFling 与空闲监听在同一帧里各弹一次（抢同一个滚动锁）
    val snapGate = remember { SnapGate() }
    val settleSpec = remember { tween<Float>(SettleMs, easing = SettleEasing) }
    var selectedTab by rememberSaveable { mutableStateOf(0) }

    // 停在两个锚点之间：甩动够快按方向走，慢速松手按当前拉过一半没有决定落点。
    // 只认速度会让头像已经进了挖孔、松手稍慢就被弹回展开，所以过一半就直接收起。
    fun snapTarget(scroll: Int, velocityY: Float): Int? {
        if (scroll <= 0 || scroll >= collapsePx) return null
        val collapse = when {
            velocityY < ProfileHeaderDefaults.CollapseFlingVelocity -> true
            velocityY > ProfileHeaderDefaults.ExpandFlingVelocity -> false
            else -> scroll * 2 >= collapsePx
        }
        return if (collapse) collapsePx else 0
    }

    // 松手时甩得够快就直接吸到收起锚点，否则弹回展开锚点；
    // onPreFling 拿到的是默认惯性开始前的速度（px/s），返回 available 即全部消费、阻止列表继续惯性。
    // 动画必须丢给独立协程：当前还在滚动锁里，直接 animateScrollTo 会把自己那一次滚动取消掉
    val snapConnection = remember(scrollState, collapsePx, scope, settleSpec) {
        object : NestedScrollConnection {
            override suspend fun onPreFling(available: Velocity): Velocity {
                val target = snapTarget(scrollState.value, available.y) ?: return Velocity.Zero
                snapGate.active = true
                scope.launch {
                    try {
                        scrollState.animateScrollTo(value = target, animationSpec = settleSpec)
                    } finally {
                        snapGate.active = false
                    }
                }
                return available
            }
        }
    }

    // 惯性滚进头部区间后停下（或拖拽零速松手）没有 onPreFling 可拦：
    // 按 Telegram `settleHeader(velocity = 0)` 的规则落回展开锚点
    LaunchedEffect(scrollState, collapsePx, settleSpec) {
        snapshotFlow { scrollState.isScrollInProgress }
            .filter { inProgress -> !inProgress }
            .collect {
                if (snapGate.active) return@collect
                val target = snapTarget(scrollState.value, 0f) ?: return@collect
                snapGate.active = true
                try {
                    scrollState.animateScrollTo(value = target, animationSpec = settleSpec)
                } finally {
                    snapGate.active = false
                }
            }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Theme.layer.base)
            .nestedScroll(snapConnection),
    ) {
        val viewportHeight = maxHeight
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val contentTop = statusBarTop + ProfileHeaderDefaults.ContentTop
        val tabsBlockHeight = 50.dp + Theme.spacing.md
        val contentHeight = (viewportHeight - contentTop - tabsBlockHeight - bottomInset)
            .coerceAtLeast(240.dp)

        // 顶栏毛玻璃：正文铺满整屏从它下面滚过；下面没内容时整条透明，有内容经过才按 TG
        // 的渐进模糊（7dp 模糊 + 页面底色 160/255，底部 32/56dp 渐隐）糊出来
        BlurredTopBar(
            modifier = Modifier.fillMaxSize(),
            barColor = Theme.layer.base,
            barAlpha = barAlpha,
            blurRadius = 7.dp,
            progressive = true,
            bar = {
                ProfileTopActions(
                    onThemeClick = onOpenTheme,
                    onSettingsClick = onOpenSettings,
                )
            },
        ) {
            // 滚动内容：铺满整屏，顶部 padding 让出展开态头部（= Telegram 列表的 paddingTop）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = viewportHeight + OverscrollSlop + ProfileHeaderDefaults.CollapseHeight)
                        .padding(top = contentTop)
                        .padding(bottom = bottomInset),
                ) {
                    ProfileTabBar(
                        selectedIndex = selectedTab,
                        onSelect = { selectedTab = it },
                    )
                    Spacer(Modifier.height(Theme.spacing.md))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(contentHeight),
                    ) {
                        when (selectedTab) {
                            0 -> EmptyState(
                                title = "还没有动态",
                                description = "发布照片和视频，展示在你的个人主页上",
                                modifier = Modifier.align(Alignment.Center),
                            )
                            else -> EmptyState(
                                title = "暂无已归档的动态",
                                description = "只有你能看到已归档的动态，除非你选择将它们保留在个人主页上。",
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                    }
                }
            }
        }

        // 固定浮层：头部（头像融挖孔 + 昵称 + 简介），压在毛玻璃顶栏与正文上
        ProfileHeader(
            scrollState = scrollState,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** 吸附动画的重入闸门：同一时间只允许一个回弹动画在跑 */
private class SnapGate {
    var active: Boolean = false
}

/**
 * 头部吸附回弹曲线：Telegram `CubicBezierInterpolator.EASE_OUT_QUINT` 的控制点 (0.23, 1, 0.32, 1)。
 * 只有资料页头部吸附用得上，因此留在页面里，不进设计系统令牌。
 */
private val SettleEasing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
private const val SettleMs = 320
