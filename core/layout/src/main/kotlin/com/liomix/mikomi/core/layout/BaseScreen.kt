package com.liomix.mikomi.core.layout

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.core.layout.shell.BlurredTopBar

/**
 * 让内容永远「比视口长一点点」，滚动范围因此恒大于 0。
 *
 * `verticalScroll` 只在「自己能滚」时才把剩余位移交给过度滚动效果
 * （`canScrollForward/Backward` 有一个为真）。内容不满一屏的页面 `maxValue = 0`，
 * 拉伸回弹会整个消失 —— 表现就是短页面「拉不动」、长页面才有拉扯感。
 * 垫 1dp 把 `maxValue` 从 0 变成 1dp 就够放行，多出来的滚动距离肉眼不可见。
 */
private val OverscrollSlop = 1.dp

/**
 * 页面骨架：底色 + 顶栏（可选）+ 头部（可选）+ 内容区，三件事只在这里做一次。
 *
 * 从上到下的顺序固定：`topBar` 浮在最上面（传了就套毛玻璃，固定在视口顶不跟内容滚），
 * `header` 紧随其后、跟着内容一起滚（比如个人资料的大头像区，滚上去会被顶栏糊掉），
 * 最后是 `content` 内容区，自适应剩余空间。没有哪一层被强制要求存在。
 *
 * 顶栏走槽位而不是塞一个 TopBar 参数，是为了让这个骨架不依赖 shell 层：
 * 没有顶栏、换成搜索栏、换成吸顶大标题，都只是少传或多传一个 composable。
 *
 * **状态栏/刘海/手势条由这里统一避让**（`WindowInsets.safeDrawing`）。宿主不再替页面让位 ——
 * 宿主一旦统一 inset，就再没有「整屏页」了：地图那种要把画面铺到状态栏底下的页面，
 * 拿到的永远是已经缩过一圈的区域。所以规矩是：**底色画到 0，内容各页自己避**。
 * 要整屏的页面（地图、播放）不用这个骨架，自己决定。
 *
 * **顶栏是浮在内容上方的毛玻璃层**：传了 [topBar] 就套 [BlurredTopBar]，内容用一段
 * 等高的占位让出位置，滚起来从顶栏底下经过时被糊掉。没传顶栏的页面不建那层 layer，
 * 直接把内容铺满。顶栏高度由它自己量，页面不再估算。
 *
 * **内容区默认纵向滚动并带平台过度滚动效果**（Android 12+ 是拉伸，低版本是光晕）：
 * 由 [OverscrollSlop] 保证短内容也能拉出拉扯感。内容自带滚动容器
 * （`LazyVerticalGrid` / `LazyColumn`）的页面传 [scrollable] = false，避免两层同向滚动抢手势。
 * 需要按滚动进度驱动头部动效的页面（如头像进挖孔）可以从外部传同一个 [scrollState]。
 *
 * 槽位顺序：`topBar`（浮层毛玻璃，固定）→ `Spacer(顶栏高度)` → `header` → `content`。
 * [header] 在滚动内容流里，所以滚上去时自然穿过顶栏下方被毛玻璃糊掉。
 *
 * [contentPadding] 与 `Container` 同一个契约：**它给了，内容就别再加**。
 * 页面级横向留白改这里；内容块自己要贴边（通栏列表、出血图）时把它清成 `PaddingValues()`，
 * 由各块自己决定缩进 —— 两层各加一次 16 就会得到 32，且看不出是哪边多给的。
 */
@Composable
fun BaseScreen(
    modifier: Modifier = Modifier,
    topBar: (@Composable () -> Unit)? = null,
    header: (@Composable () -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = Theme.spacing.lg),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(Theme.spacing.md),
    scrollable: Boolean = true,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Theme.layer.base),
    ) {
        if (topBar == null) {
            ScreenContent(
                barHeight = 0.dp,
                contentPadding = contentPadding,
                verticalArrangement = verticalArrangement,
                scrollable = scrollable,
                scrollState = scrollState,
                header = header,
                contentWindowInsets = WindowInsets.safeDrawing,
                content = content,
            )
        } else {
            BlurredTopBar(
                modifier = Modifier.fillMaxSize(),
                // 正文滚进顶栏下面才渐入模糊：上边距让出顶栏，正文真正越过的内容算在 contentGap 里
                scrollState = if (scrollable) scrollState else null,
                contentGap = contentPadding.calculateTopPadding(),
                // 顶栏毛玻璃必须把状态栏一起盖住：返回键/标题按顶部 + 左右安全区避让，
                // 量出来的 barHeight 就含状态栏高度，糊的那块从屏幕顶边一直铺到栏底
                bar = {
                    Box(
                        modifier = Modifier.windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                        ),
                    ) {
                        topBar()
                    }
                },
            ) { barHeight ->
                ScreenContent(
                    barHeight = barHeight,
                    contentPadding = contentPadding,
                    verticalArrangement = verticalArrangement,
                    scrollable = scrollable,
                    scrollState = scrollState,
                    header = header,
                    // 顶部已由顶栏占位让出（含状态栏）：内容区只避让左右与底部，
                    // 否则状态栏会被让两次，顶栏和内容之间空出一条
                    contentWindowInsets = WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                    ),
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun ScreenContent(
    barHeight: Dp,
    contentPadding: PaddingValues,
    verticalArrangement: Arrangement.Vertical,
    scrollable: Boolean,
    scrollState: ScrollState,
    header: (@Composable () -> Unit)?,
    contentWindowInsets: WindowInsets,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 视口高度只能在 verticalScroll 外侧量到：滚动之后量到的是内容总高
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(contentWindowInsets),
    ) {
        val density = LocalDensity.current
        // 头部高度：内容不满一屏时也要让头部能完整滚出去，否则有头部的短页面
        // maxValue 只剩 1dp，滚不动、头部动效也触发不了
        var headerHeight by remember { mutableStateOf(0.dp) }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (scrollable) Modifier.verticalScroll(scrollState) else Modifier)
                .then(
                    if (scrollable) {
                        Modifier.heightIn(min = maxHeight + OverscrollSlop + headerHeight)
                    } else {
                        Modifier
                    },
                )
                .padding(contentPadding)
                // 顶栏是浮在内容上方的毛玻璃：用上边距让出它的高度（放在滚动内容里跟着滚），
                // 不用 Spacer 子项，避免和 verticalArrangement 的间距再叠一层、让栏下多出一条缝
                .padding(top = barHeight),
            verticalArrangement = verticalArrangement,
        ) {
            if (header != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { headerHeight = with(density) { it.height.toDp() } },
                ) {
                    header()
                }
            }
            content()
        }
    }
}
