package com.liomix.mikomi.core.layout.shell

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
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

/**
 * TG `BaseFragmentSimpleGlass.createActionBarFadeDrawable` 的渐进顶栏参数：
 * - 模糊只铺到顶栏底部，底边 32dp 内把模糊结果渐隐；
 * - 底色（页面底色）按 160/255 的不透明度叠在模糊上，底边 56dp 内渐隐；
 * - 没有 RenderEffect 的回退路径只铺底色，按 210/255 叠在底边 48dp 内渐隐。
 */
private object TopBarFade {
    val MaskFade = 32.dp
    val OverlayFade = 56.dp
    val FallbackFade = 48.dp
    const val OverlayAlpha = 160f / 255f
    const val FallbackAlpha = 210f / 255f
}

/**
 * 带毛玻璃底的顶栏：内容滚到顶栏下方时，被顶栏「模糊 + 压一层底色」。
 *
 * 用法是两个槽位，顶栏真实高度由组件自己量出来交给内容：
 *
 * ```kotlin
 * BlurredTopBar(bar = { TopBar(title = "主题", onBack = onBack) }) { barHeight ->
 *     Column(Modifier.verticalScroll(scrollState)) {
 *         Spacer(Modifier.height(barHeight))
 *         …
 *     }
 * }
 * ```
 *
 * ## 为什么不能直接用 `Modifier.blur`
 * `Modifier.blur` 只能模糊自己这一层；顶栏是透明的，对其模糊等于糊空气。
 * 要模糊的是它背后的内容，所以先把内容区的绘制指令录进一个 [GraphicsLayer]，
 * 顶栏再从这层里裁出自己那一段盖上去。录的是绘制指令而不是重新组合内容 ——
 * 后者会让列表多一份滚动状态，滚起来立刻露馅。
 *
 * ## 平台降级
 * `RenderEffect` 是 API 31+。低版本连录制都跳过，顶栏只铺一层近实底色
 * （[Theme.layer] 的 `barFallbackAlpha`）；有模糊时先铺底色挡住原内容，
 * 再把模糊层按 `barBlurAlpha` 叠上去，否则清晰原件会透出来和模糊副本叠成「没糊」。
 *
 * ## [progressive]：照 TG 个人页顶栏的做法
 * `barAlpha` 为 0 时整条顶栏透明（只剩栏内图标），底下没东西时不出现色差；
 * 出现时模糊与底色都从底边向内渐隐（[TopBarFade]），底色由调用方传页面底色。
 * 默认关闭，既有页面的整块顶栏观感不变。
 *
 * @param barColor 模糊之上那层底色；`Color.Transparent` 表示只要模糊、不要额外染色
 * @param barAlpha 这条栏「有多实」：0 = 完全透明，1 = 完整毛玻璃。接滚动进度时用 lambda，
 *   逐帧值只在绘制阶段读，不触发重组
 * @param blurRadius 模糊半径，默认取 [Theme.layer]
 * @param reserveSpace 是否让内容等顶栏量出高度后再组合，默认 `true`
 * @param progressive 是否使用底边渐隐的渐进模糊（TG action bar fade）；默认 `false`
 * @param bar 顶栏内容（标题、返回键等），高度由它决定
 * @param content 页面内容，参数是量出来的顶栏高度，直接拿去占位或做 `contentPadding`
 */
@Composable
fun BlurredTopBar(
    modifier: Modifier = Modifier,
    barColor: Color = Theme.layer.bar,
    barAlpha: () -> Float = { 1f },
    blurRadius: Dp = Theme.layer.barBlurRadius,
    reserveSpace: Boolean = true,
    progressive: Boolean = false,
    bar: @Composable () -> Unit,
    content: @Composable BoxScope.(barHeight: Dp) -> Unit,
) {
    val layer = Theme.layer
    val blurLayer = rememberGraphicsLayer()
    // 模糊层自己带一层页面底色：顶栏只取模糊结果时（barColor 透明），
    // 背后那层必须是页面本身，而不是透明的空气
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

        // 顶栏：自己的 bounds 就是裁剪框，模糊层只露出这一段
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { size ->
                    barHeight = with(density) { size.height.toDp() }
                    barMeasured = true
                }
                .clipToBounds()
                .drawWithContent {
                    val strength = barAlpha().coerceIn(0f, 1f)
                    if (strength > 0f) {
                        if (progressive) {
                            drawProgressiveGlass(blurLayer, strength, blurEnabled, barColor)
                            drawContent()
                            return@drawWithContent
                        }
                        val translucent = barColor.alpha <= 0f
                        if (!translucent) {
                            // 先铺底色挡住下面的原内容，清晰原件才不会从缝里透出来
                            drawRect(
                                barColor.copy(
                                    alpha = maxOf(barColor.alpha, layer.barFallbackAlpha) * strength,
                                ),
                            )
                        }
                        if (blurEnabled) {
                            blurLayer.alpha = if (translucent) strength else layer.barBlurAlpha * strength
                            drawLayer(blurLayer)
                        }
                    }
                    // drawWithContent 不会自动画子内容，漏了这行顶栏控件就全不见了
                    drawContent()
                },
        ) {
            bar()
        }
    }
}

/**
 * TG 顶栏渐进玻璃：整体按 [strength] 淡入，模糊底边 32dp 渐隐、底色 160/255 底边 56dp 渐隐。
 * 无模糊（API < 31）时退回底色 210/255、底边 48dp 渐隐。
 */
private fun DrawScope.drawProgressiveGlass(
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
    if (blurEnabled) {
        // 模糊结果只在底边 MaskFade 内渐隐：上面整段保留，下面线性收到 0
        drawContext.canvas.saveLayer(bounds, Paint())
        drawLayer(blurLayer)
        drawRect(
            brush = bottomFadeBrush(
                color = Color.White,
                fadePx = TopBarFade.MaskFade.toPx(),
            ),
            blendMode = BlendMode.DstIn,
        )
        drawContext.canvas.restore()
        drawRect(
            brush = bottomFadeBrush(
                color = barColor.copy(alpha = TopBarFade.OverlayAlpha),
                fadePx = TopBarFade.OverlayFade.toPx(),
            ),
        )
    } else {
        drawRect(
            brush = bottomFadeBrush(
                color = barColor.copy(alpha = TopBarFade.FallbackAlpha),
                fadePx = TopBarFade.FallbackFade.toPx(),
            ),
        )
    }
    drawContext.canvas.restore()
}

private fun DrawScope.bottomFadeBrush(color: Color, fadePx: Float): Brush {
    val total = size.height
    if (total <= 0f) return Brush.verticalGradient(listOf(color, color))
    val start = ((total - fadePx) / total).coerceIn(0f, 1f)
    return Brush.verticalGradient(
        0f to color,
        start to color,
        1f to color.copy(alpha = 0f),
    )
}
