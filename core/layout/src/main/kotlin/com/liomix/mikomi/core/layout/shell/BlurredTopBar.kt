package com.liomix.mikomi.core.layout.shell

import android.os.Build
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.designsystem.Theme

/** 玻璃底：近实底色先挡住原内容（低版本无模糊时这就是全部） */
private const val ScrimAlpha = 0.95f

/** 模糊层叠在底色之上的不透明度 */
private const val BlurAlpha = 0.65f

/**
 * 毛玻璃顶栏宿主：录一份内容图层，正文滚到栏下面才糊出来；整条栏是一块边界清晰的矩形玻璃，
 * 不做底边渐隐（会发雾）。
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
 * - 正文还没滚过这段距离时整条栏（底色 + 模糊）都不画，只剩栏内控件；
 * - 正文一越过栏底进入顶栏下面，立刻满强度显示；
 * - 给 [barAlpha] 时直接按它来（首页这类随滚动连续渐变透明度的页面）。
 *
 * ## 安全区归宿主
 * 玻璃必须盖到状态栏后面，而控件必须避开状态栏与横屏挖孔：两者同时成立只能由宿主统一做 ——
 * 外层玻璃盒子的高度含安全区（[barHeight] 也含），内层内容盒按 `safeDrawing(Top + Horizontal)` 让位。
 *
 * ## 为什么不能直接用 `Modifier.blur`
 * `Modifier.blur` 只能模糊自己这一层；顶栏是透明的，对其模糊等于糊空气。
 * 要模糊的是它背后的内容，所以先把内容区的绘制指令录进一个 [GraphicsLayer]，
 * 顶栏再从这层里裁出自己那一段盖上去。录的是绘制指令而不是重新组合内容 ——
 * 后者会让列表多一份滚动状态，滚起来立刻露馅。
 *
 * ## 平台降级
 * `RenderEffect` 是 API 31+。低版本连录制都跳过，只铺 [ScrimAlpha] 的近实底色。
 *
 * @param barColor 模糊之上那层底色，默认页面底色 [Theme.layer.base]（才不会出现栏与页的色差）
 * @param blurRadius 模糊半径，默认 20dp（比薄顶栏的 12dp 更糊，压住经过的正文）
 * @param scrollState 正文滚动状态；传了才能算出正文是否进入顶栏
 * @param contentGap 正文第一项初始离栏底的距离（上边距 / 头部占位）
 * @param barAlpha 外部直接给这条栏的不透明度（0..1），给了就替代 `scrollState` 的二值判断；
 *   在绘制阶段读取，逐帧变化不会触发重组
 * @param reserveSpace 是否让内容等顶栏量出高度后再组合，默认 `true`
 * @param bar 顶栏内容（常规 TopBar / 页面自定义顶栏），只排控件；高度与安全区由这里管
 * @param content 页面内容，参数是量出来的顶栏高度（含安全区），直接拿去占位或做 `contentPadding`
 */
@Composable
fun BlurredTopBar(
    modifier: Modifier = Modifier,
    barColor: Color = Theme.layer.base,
    blurRadius: Dp = 20.dp,
    scrollState: ScrollState? = null,
    contentGap: Dp = 0.dp,
    barAlpha: (() -> Float)? = null,
    reserveSpace: Boolean = true,
    bar: @Composable () -> Unit,
    content: @Composable BoxScope.(barHeight: Dp) -> Unit,
) {
    val blurLayer = rememberGraphicsLayer()
    // 模糊层自己带一层页面底色：顶栏只取模糊结果时，背后那层就是页面本身
    val backdrop = MaterialTheme.colorScheme.background
    val blurEnabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    if (blurEnabled) {
        val radiusPx = with(LocalDensity.current) { blurRadius.toPx() }
        // 必须在 layer 被画之前设好；Clamp 而不是 Decal：顶栏贴着屏幕边缘，Decal 会让最外圈发暗
        SideEffect {
            blurLayer.renderEffect = BlurEffect(radiusPx, radiusPx, TileMode.Clamp)
        }
    }

    val density = LocalDensity.current
    val gapPx = with(density) { contentGap.toPx() }
    // 高度必须是状态：测量阶段就算好也没用，内容需要在拿到值后重新组合
    var barHeight by remember { mutableStateOf(0.dp) }
    var barMeasured by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        // 内容：录一份给顶栏当模糊源，同时照常画到屏幕
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    if (blurEnabled) {
                        blurLayer.record {
                            drawRect(backdrop)
                            this@drawWithContent.drawContent()
                        }
                    }
                    drawContent()
                },
        ) {
            // 高度未知时先不组合内容，避免 Lazy 列表拿到错误的 contentPadding 后停在顶栏下
            // 空的顶栏没有高度可等，量到 0 也算量完
            if (!reserveSpace || barMeasured) content(barHeight)
        }

        // 顶栏：外层盒子的 bounds 就是玻璃范围与裁剪框（含状态栏，玻璃盖到屏幕顶边）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { size ->
                    barHeight = with(density) { size.height.toDp() }
                    barMeasured = true
                }
                .clipToBounds()
                .drawWithContent {
                    // 正文还没进到栏下面 → 0，整条透明；一进到栏下面 → 立刻满强度。
                    // 外部给了 barAlpha 就按它来（首页这类要连续进度的页面）
                    val strength = barAlpha?.invoke() ?: if (scrollState == null) {
                        1f
                    } else {
                        if (scrollState.value > gapPx) 1f else 0f
                    }
                    if (strength > 0f) {
                        drawGlass(blurLayer, strength.coerceIn(0f, 1f), blurEnabled, barColor)
                    }
                    // drawWithContent 不会自动画子内容，漏了这行顶栏控件就全不见了
                    drawContent()
                },
        ) {
            // 控件让开状态栏与横屏挖孔：内缩在玻璃盒子里面，所以玻璃仍盖到屏幕顶边
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    ),
            ) {
                bar()
            }
        }
    }
}

/**
 * 整块玻璃：整条栏是一块边界清晰的矩形，没有渐隐。
 *
 * 顺序照参考项目不能反：**先铺 0.95 的不透明底色挡住原内容**，再把模糊结果按 0.65 浮上去。
 * 反过来写（模糊层 + 半透明底）时，清晰的原件会从缝里透出来，和模糊副本叠在一起，
 * 看起来像「根本没糊」。低版本没有模糊时，这层近实底色就是全部。
 */
private fun DrawScope.drawGlass(
    blurLayer: GraphicsLayer,
    strength: Float,
    blurEnabled: Boolean,
    barColor: Color,
) {
    val width = size.width
    val height = size.height
    if (width <= 0f || height <= 0f) return
    val bounds = Rect(0f, 0f, width, height)
    drawContext.canvas.saveLayer(bounds, Paint().apply { alpha = strength })
    drawRect(barColor.copy(alpha = ScrimAlpha))
    if (blurEnabled) {
        drawContext.canvas.saveLayer(bounds, Paint().apply { alpha = BlurAlpha })
        drawLayer(blurLayer)
        drawContext.canvas.restore()
    }
    drawContext.canvas.restore()
}
