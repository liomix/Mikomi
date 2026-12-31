package com.liomix.mikomi.core.layout

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.componentpro.OverscrollContainer
import com.liomix.mikomi.core.componentpro.shatter.ShatterHost
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.core.layout.shell.BlurredTopBar

/**
 * 页面骨架：底色 + 顶栏（可选）+ 内容区，三件事只在这里做一次。
 *
 * `topBar` 浮在最上面（传了就套毛玻璃，固定在视口顶不跟内容滚），`content` 内容区自适应剩余空间。
 * 头部（大标题、头像区之类）直接作为 `content` 的第一个子项写，跟着内容一起滚、滚上去被顶栏糊掉。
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
 * 滚动容器统一交给 [OverscrollContainer]（短内容垫 1dp 滚动余量，保证拉得出拉扯感）。
 * 内容自带滚动容器（`LazyVerticalGrid` / `LazyColumn`）的页面传 [scrollable] = false，
 * 避免两层同向滚动抢手势。需要按滚动进度驱动头部动效的页面（如头像进挖孔）可以从外部传同一个 [scrollState]。
 *
 * 槽位顺序：`topBar`（浮层毛玻璃，固定）→ `Spacer(顶栏高度)` → `content`。
 *
 * **页面级粉碎粒子宿主**：内容区统一套 [ShatterHost] —— 页面里列表 / 网格的 `DeleteTarget`
 * 尘粒画在整块内容之上、顶栏毛玻璃之下，固定于视口不随内容滚动；页面内的删除列表不用再各自包宿主。
 *
 * [contentPadding] 与 `Container` 同一个契约：**它给了，内容就别再加**。
 * 页面级横向留白改这里；内容块自己要贴边（通栏列表、出血图）时把它清成 `PaddingValues()`，
 * 由各块自己决定缩进 —— 两层各加一次 16 就会得到 32，且看不出是哪边多给的。
 */
@Composable
fun BaseLayout(
    modifier: Modifier = Modifier,
    topBar: (@Composable () -> Unit)? = null,
    /** 内容是否铺到状态栏后面：true 时顶部不再统一避让，由内容首块自己按状态栏让位；仅无 topBar 时有意义 */
    underStatusBar: Boolean = false,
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
            BaseContent(
                barHeight = 0.dp,
                contentPadding = contentPadding,
                verticalArrangement = verticalArrangement,
                scrollable = scrollable,
                scrollState = scrollState,
                contentWindowInsets = if (underStatusBar) {
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                } else {
                    WindowInsets.safeDrawing
                },
                content = content,
            )
        } else {
            BlurredTopBar(
                modifier = Modifier.fillMaxSize(),
                // 正文滚进顶栏下面才渐入模糊：上边距让出顶栏，正文真正越过的内容算在 contentGap 里
                scrollState = if (scrollable) scrollState else null,
                contentGap = contentPadding.calculateTopPadding(),
                // 顶栏毛玻璃必须把状态栏一起盖住、控件避开状态栏，都由 BlurredTopBar 统一负责
                bar = { topBar() },
            ) { barHeight ->
                BaseContent(
                    barHeight = barHeight,
                    contentPadding = contentPadding,
                    verticalArrangement = verticalArrangement,
                    scrollable = scrollable,
                    scrollState = scrollState,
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
private fun BaseContent(
    barHeight: Dp,
    contentPadding: PaddingValues,
    verticalArrangement: Arrangement.Vertical,
    scrollable: Boolean,
    scrollState: ScrollState,
    contentWindowInsets: WindowInsets,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 滚动容器统一走 OverscrollContainer：视口高度在滚动外侧量，短内容垫 1dp 也能拉出过度滚动；
    // 顶栏是浮在内容上方的毛玻璃，用上边距让出它的高度（放在滚动内容里跟着滚），
    // 不另起 Spacer 子项，避免和 verticalArrangement 的间距再叠一层、让栏下多出一条缝
    val layoutDirection = LocalLayoutDirection.current
    val scrollContentPadding = PaddingValues(
        start = contentPadding.calculateStartPadding(layoutDirection),
        top = contentPadding.calculateTopPadding() + barHeight,
        end = contentPadding.calculateEndPadding(layoutDirection),
        bottom = contentPadding.calculateBottomPadding(),
    )
    ShatterHost(modifier = Modifier.fillMaxSize()) {
        OverscrollContainer(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(contentWindowInsets),
            scrollState = scrollState,
            scrollable = scrollable,
            verticalArrangement = verticalArrangement,
            contentPadding = scrollContentPadding,
            content = content,
        )
    }
}
