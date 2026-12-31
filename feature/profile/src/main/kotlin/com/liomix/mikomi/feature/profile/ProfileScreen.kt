package com.liomix.mikomi.feature.profile

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.model.AnimePreview
import com.liomix.mikomi.core.model.WatchHistory
import com.liomix.mikomi.core.componentpro.shatter.ShatterHost
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.core.layout.shell.BlurredTopBar
import com.liomix.mikomi.core.layout.shell.BottomNavigationBarDefaults
import com.liomix.mikomi.core.layout.shell.LocalBottomBarInset
import com.liomix.mikomi.feature.profile.shared.CollectContent
import com.liomix.mikomi.feature.profile.shared.HistoryContent
import com.liomix.mikomi.feature.profile.shared.ProfileOverlay
import com.liomix.mikomi.feature.profile.util.OverlayDefaults
import com.liomix.mikomi.feature.profile.shared.ProfileTabBar
import com.liomix.mikomi.feature.profile.shared.ProfileTopBar
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/** 短内容也要能滚完整个头部（与 BaseLayout 的过度滚动留白同一思路） */
private val OverscrollSlop = 1.dp

/**
 * 「我的」：按 Telegram 13.4.6 本人资料页的特殊页结构实现，不走 `BaseLayout`：
 * 滚动区铺满整屏，正文从毛玻璃顶栏下面滚过，头部（头像/昵称/简介）是固定浮层，滚动区顶部用
 * [OverlayDefaults.ContentTop]（动作栏 + 可折叠头 = 224dp）让出展开态头部。
 *
 * 页面内容：
 * - 顶栏：左上主题色板裸图标、右上设置齿轮裸图标；
 * - 浮层：[ProfileOverlay] 按滚动进度把头像融进前摄挖孔，昵称「Liomix」与简介
 *   「Mikomi真好用」同步上移到动作栏居中区并保持显示；
 * - 内容：固定两条标签「历史 / 收藏」；历史订阅本地观看记录，收藏订阅本地收藏表。
 *
 * ## 头部吸附锚点（对应 Telegram `settleHeader` 的无操作行分支）
 * 没有操作按钮行，头部只有两个稳定锚点：**0 全展开** 与 **[OverlayDefaults.CollapseHeight] 收起**。
 * 松手/惯性停在两者之间时，用 `EASE_OUT_QUINT` 曲线吸附：
 * - 上甩够快（速度低于 [OverlayDefaults.CollapseFlingVelocity]）或已经拉过一半
 *   （头像已经进到挖孔一半以上）→ 吸到收起锚点，不会白白弹回；
 * - 下甩够快（速度高于 [OverlayDefaults.ExpandFlingVelocity]）或还没过一半 → 弹回展开锚点。
 * 越过收起锚点进入正文后不再干预滚动。
 *
 * 历史卡片点击通过 `onHistoryClick` 把整条记录交给 app 层直接进播放页（同源同线路同集）；
 * 收藏卡片点击通过 `onCollectClick` 把入场预览交给 app 层进详情（带共享封面转场）；
 * 收藏区右上箭头经 `onOpenCollections` 进完整收藏页。
 */
@Composable
fun ProfileScreen(
    onHistoryClick: (WatchHistory) -> Unit,
    onCollectClick: (AnimePreview) -> Unit,
    onOpenTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenHistory: () -> Unit = {},
    onOpenCollections: () -> Unit = {},
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val collapsePx = with(density) { OverlayDefaults.CollapseHeight.roundToPx() }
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
            velocityY < OverlayDefaults.CollapseFlingVelocity -> true
            velocityY > OverlayDefaults.ExpandFlingVelocity -> false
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
        val contentTop = statusBarTop + OverlayDefaults.ContentTop
        val tabsBlockHeight = 50.dp + Theme.spacing.md
        // 内容卡片要更高一截：头像收进挖孔（滚动收起高度）时，卡片下沿正好停在底部导航栏上方一点。
        // 底栏视觉顶边 = 视口底 - 手势条 - (底栏总占位 - 顶边距)；卡片下沿与它留一个 spacing.sm。
        val barInset = LocalBottomBarInset.current
        val bottomBarTop = if (barInset > 0.dp) {
            viewportHeight - bottomInset - (barInset - BottomNavigationBarDefaults.TopMargin)
        } else {
            viewportHeight - bottomInset
        }
        val contentHeight = (
            bottomBarTop - Theme.spacing.sm - contentTop - tabsBlockHeight +
                OverlayDefaults.CollapseHeight
            ).coerceAtLeast(240.dp)

        // 顶栏毛玻璃：正文铺满整屏从它下面滚过；下面没内容时整条透明，有内容经过立刻糊出来
        BlurredTopBar(
            modifier = Modifier.fillMaxSize(),
            // 标签栏初始在栏底下方 CollapseHeight；只有它真滚进顶栏下面才立刻显形
            scrollState = scrollState,
            contentGap = OverlayDefaults.CollapseHeight,
            bar = {
                ProfileTopBar(
                    onThemeClick = onOpenTheme,
                    onSettingsClick = onOpenSettings,
                )
            },
        ) {
            // 页面级粉碎粒子宿主：历史 / 收藏卡片删除时的尘粒画在整块内容之上、顶栏与头部浮层之下，
            // 固定在视口层不随滚动位移；卡片内容不再各自包宿主
            ShatterHost(modifier = Modifier.fillMaxSize()) {
                // 滚动内容：铺满整屏，顶部 padding 让出展开态头部（= Telegram 列表的 paddingTop）
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState, overscrollEffect = null),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = viewportHeight + OverscrollSlop + OverlayDefaults.CollapseHeight)
                            .padding(top = contentTop)
                            .padding(bottom = bottomInset),
                    ) {
                        ProfileTabBar(
                            selectedIndex = selectedTab,
                            onSelect = { selectedTab = it },
                            contentModifier = Modifier.height(contentHeight),
                        ) {
                            when (selectedTab) {
                                0 -> HistoryContent(
                                    items = state.history,
                                    onItemClick = onHistoryClick,
                                    onDeleteHistory = { animeId -> viewModel.removeHistory(listOf(animeId)) },
                                    onOpenHistory = onOpenHistory,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                else -> CollectContent(
                                    items = state.collections,
                                    onAnimeClick = onCollectClick,
                                    onRemoveCollected = { animeId -> viewModel.removeCollected(listOf(animeId)) },
                                    onOpenCollections = onOpenCollections,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 固定浮层：头部（头像融挖孔 + 昵称 + 简介），压在毛玻璃顶栏与正文上
        ProfileOverlay(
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
