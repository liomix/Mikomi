package com.liomix.mikomi.core.layout.shell

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Glass
import com.liomix.mikomi.core.component.LocalBackdrop
import com.liomix.mikomi.core.component.LocalInsideBackdropSource
import com.liomix.mikomi.core.component.backdropSource
import com.liomix.mikomi.core.component.rememberBackdrop
import com.liomix.mikomi.core.designsystem.GlassRole
import com.liomix.mikomi.core.designsystem.Theme

/** 顶栏模糊半径默认值：比薄顶栏的 12dp 更糊，压住经过的正文 */
private val DefaultBarBlurRadius = 20.dp

/** 正文刚越过栏底后，顶栏玻璃渐显完的距离 */
private val TopBarFadeDistance = 24.dp

/**
 * 毛玻璃顶栏宿主：整条栏是一块边界清晰的矩形玻璃，不做底边渐隐（会发雾）。
 *
 * 它只管「栏怎么浮在滚动内容上并糊背后」：栏内放什么由 [bar] 槽位决定 ——
 * 常规页放 [TopBar]，首页、个人页放自己的顶栏内容（各自 feature 的 shared/ 里）。
 * **玻璃与安全区避让只在这里做一次**：栏内容不要自己画模糊底、也不要自己加状态栏内缩。
 *
 * 用法是两个槽位，顶栏真实高度由组件自己量出来交给内容：
 *
 * ```kotlin
 * BlurredTopBar(scrollState = scrollState, content = { ... }) { barHeight ->
 *     Column(Modifier.verticalScroll(scrollState)) { … }
 * }
 * ```
 *
 * 显隐由 [scrollState] + [contentGap] 自动算出，顶栏不需要各页手写进度：
 * - `contentGap`：滚动内容第一项在初始状态离栏底的额外距离（默认 0；
 *   BaseLayout 传 `contentPadding` 的上边距，个人页传头部收起高度）；
 * - 正文还没滚过这段距离时整条栏都不画，只剩栏内控件；
 * - 越过栏底后 [TopBarFadeDistance] 内平滑显形（玻璃强度在绘制阶段读取）；
 * - 给 [barAlpha] 时直接按它来（首页这类随滚动连续渐变透明度的页面）。
 *
 * ## 安全区归宿主
 * 玻璃必须盖到状态栏后面，而控件必须避开状态栏与横屏挖孔：两者同时成立只能由宿主统一做 ——
 * 外层玻璃盒子的高度含安全区（[barHeight] 也含），内层内容盒按 `safeDrawing(Top + Horizontal)` 让位。
 *
 * ## 取景统一走 [rememberBackdrop]
 * 内容录一份页面级背景源，顶栏玻璃就是一块普通的 [Glass]：和底栏、卡片、Toast 同一套绘制，
 * 不再自己维护图层和 `saveLayer`。栏内的玻璃（如首页搜索入口）也取这份页面级源。
 *
 * ## 平台降级
 * `RenderEffect` 是 API 31+。低版本连录制都跳过，[Glass] 自动退回薄纱玻璃。
 *
 * @param barColor 模糊之上的染色底色，默认页面底色 [Theme.layer.base]（才不会出现栏与页的色差）
 * @param blurRadius 模糊半径，默认 20dp
 * @param scrollState 正文滚动状态；传了才能算出正文是否进入顶栏
 * @param contentGap 正文第一项初始离栏底的距离（上边距 / 头部占位）
 * @param barAlpha 外部直接给这条栏的显隐强度（0..1），给了就替代 `scrollState` 的判断；
 *   在绘制阶段读取，逐帧变化不会触发重组
 * @param reserveSpace 是否让内容等顶栏量出高度后再组合，默认 `true`
 * @param bar 顶栏内容（常规 TopBar / 页面自定义顶栏），只排控件；高度与安全区由这里管
 * @param content 页面内容，参数是量出来的顶栏高度（含安全区），直接拿去占位或做 `contentPadding`
 */
@Composable
fun BlurredTopBar(
    modifier: Modifier = Modifier,
    barColor: Color = Theme.layer.base,
    blurRadius: Dp = DefaultBarBlurRadius,
    scrollState: ScrollState? = null,
    contentGap: Dp = 0.dp,
    barAlpha: (() -> Float)? = null,
    reserveSpace: Boolean = true,
    bar: @Composable () -> Unit,
    content: @Composable BoxScope.(barHeight: Dp) -> Unit,
) {
    val density = LocalDensity.current
    val gapPx = with(density) { contentGap.toPx() }
    val fadePx = with(density) { TopBarFadeDistance.toPx() }
    val glassAlpha = Theme.glass.alphaOf(GlassRole.Bar)

    // 页面级背景源：正文录一份，顶栏从里面取自己背后那一段
    val backdrop = rememberBackdrop(blurRadius)

    // 高度必须是状态：测量阶段就算好也没用，内容需要在拿到值后重新组合
    var barHeight by remember { mutableStateOf(0.dp) }
    var barMeasured by remember { mutableStateOf(false) }

    // 整条栏的显隐强度：绘制阶段读取，滚动时只触发重绘
    val strength = {
        barAlpha?.invoke() ?: if (scrollState == null) {
            1f
        } else {
            ((scrollState.value - gapPx) / fadePx).coerceIn(0f, 1f)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 内容：录一份给顶栏取景，同时照常画到屏幕
        CompositionLocalProvider(
            LocalBackdrop provides backdrop,
            LocalInsideBackdropSource provides true,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .backdropSource(backdrop),
            ) {
                // 高度未知时先不组合内容，避免 Lazy 列表拿到错误的 contentPadding 后停在顶栏下
                // 空的顶栏没有高度可等，量到 0 也算量完
                if (!reserveSpace || barMeasured) content(barHeight)
            }
        }

        // 顶栏：外层盒子的 bounds 就是玻璃范围与裁剪框（含状态栏，玻璃盖到屏幕顶边）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { size ->
                    barHeight = with(density) { size.height.toDp() }
                    barMeasured = true
                }
                .clipToBounds(),
        ) {
            CompositionLocalProvider(
                LocalBackdrop provides backdrop,
                LocalInsideBackdropSource provides false,
            ) {
                Glass(
                    alpha = { glassAlpha },
                    strength = strength,
                    color = barColor,
                    shape = RectangleShape,
                    border = false,
                    modifier = Modifier.matchParentSize(),
                )
                // 控件让开状态栏与横屏挖孔：内缩在玻璃盒子里面，所以玻璃仍盖到屏幕顶边
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                            ),
                        ),
                ) {
                    bar()
                }
            }
        }
    }
}
