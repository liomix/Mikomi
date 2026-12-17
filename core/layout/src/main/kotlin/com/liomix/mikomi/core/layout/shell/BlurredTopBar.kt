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
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.designsystem.Theme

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
 * @param barColor 模糊之上那层底色；`Color.Transparent` 表示只要模糊、不要额外染色
 * @param barAlpha 这条栏「有多实」：0 = 完全透明，1 = 完整毛玻璃。接滚动进度时用 lambda，
 *   逐帧值只在绘制阶段读，不触发重组
 * @param blurRadius 模糊半径，默认取 [Theme.layer]
 * @param reserveSpace 是否让内容等顶栏量出高度后再组合，默认 `true`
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
