package com.liomix.mikomi.core.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.theme.GlassKind
import com.liomix.mikomi.core.theme.GlassRole
import com.liomix.mikomi.core.theme.SimulatedGlassTint
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.core.theme.colorOf
import com.liomix.mikomi.core.theme.defaultKind
import com.liomix.mikomi.core.theme.glassBorder
import com.liomix.mikomi.core.theme.glassColor
import com.liomix.mikomi.core.theme.glassSheen
import com.liomix.mikomi.core.theme.surfaceColor

/**
 * 顶部微光：从顶边向下渐隐的白光，强弱随染色变化。
 *
 * 形状是固定的，只有强度在变 —— 定成一条常量渐变，绘制时用 alpha 乘出强度，
 * 不在每帧重建 [Brush] / Shader（与 Haze 复用绘制资源的思路一致）。
 */
private val SheenBrush = Brush.verticalGradient(
    0f to Color.White,
    0.45f to Color.Transparent,
)

/**
 * 玻璃自己的坐标。
 *
 * 必须是快照状态，而且要用 `neverEqualPolicy`：`onGloballyPositioned` 回调每次都传
 * **同一个** `LayoutCoordinates` 实例，只是内部位置变了；默认的结构相等策略会认为值没变、
 * 不发失效通知，绘制就永远停在第一帧的平移量上（滑动控件时采样窗口错位到屏幕外）。
 * 绘制阶段读它，位置变化只让绘制失效，不触发重组。
 */
private class GlassPosition {
    var coords by mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy())
}

/**
 * 玻璃：全 App 唯一的玻璃入口，真假毛玻璃都在这里画。
 *
 * [role] 决定底色、透明度来源与默认形态（卡片模拟、栏与浮层实时取景）。
 * 实时毛玻璃从背景源取景，无源或坐标未就绪时自动退回薄纱；模拟毛玻璃不取景，
 * 用材质底色 × 不透明度合成。
 *
 * 常驻玻璃只写 [role]；[color] / [alpha] / [strength] 覆写均按绘制阶段求值，
 * 逐帧变化不会触发重组；[border] 控制是否画发丝边。
 *
 * @param role 归属：决定底色、透明度与默认形态
 * @param kind 形态：默认由 [role] 决定，特例才显式指定
 * @param simulatedTint 模拟毛玻璃底色策略：默认主题色，[SimulatedGlassTint.Inverse] 反相黑白（日黑 / 夜白）
 * @param color 底色覆写（动态 lambda）
 * @param alpha 染色不透明度覆写
 * @param strength 整块强度，0 时整块不画
 */
@Composable
fun Glass(
    role: GlassRole,
    modifier: Modifier = Modifier,
    kind: GlassKind = role.defaultKind,
    shape: Shape = MaterialTheme.shapes.large,
    border: Boolean = true,
    simulatedTint: SimulatedGlassTint = SimulatedGlassTint.Theme,
    color: (() -> Color)? = null,
    alpha: (() -> Float)? = null,
    strength: () -> Float = { 1f },
    content: @Composable BoxScope.() -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val glass = Theme.glass
    val hairline = Theme.dimension.hairline
    val roleColor = Theme.layer.colorOf(role)
    // 显式 color 优先级最高；否则按令牌解析模拟毛玻璃底色（主题色控制 / 反相黑白）
    val tintedRoleColor = simulatedTint.surfaceColor(roleColor)
    val surfaceColor: () -> Color = color ?: { tintedRoleColor }
    val roleAlpha = glass.alphaOf(role)
    val surfaceAlpha: () -> Float = alpha ?: { roleAlpha }
    // 只有实时毛玻璃才需要坐标与取景源；模拟毛玻璃从不取景
    val source = if (kind == GlassKind.Real) {
        LocalBackdrop.current?.takeIf { !LocalInsideBackdropSource.current }
    } else {
        null
    }
    val position = remember { GlassPosition() }

    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (source != null) {
                    Modifier.onGloballyPositioned { position.coords = it }
                } else {
                    Modifier
                },
            )
            // 缓存只与尺寸/形状有关的绘制资源：描边路径、发丝线、淡出 Paint 每帧复用
            .drawWithCache {
                val outline = shape.createOutline(size, layoutDirection, this)
                val borderStroke = Stroke(width = hairline.toPx())
                val fadePaint = Paint()
                onDrawBehind {
                    drawGlass(
                        scheme = scheme,
                        outline = outline,
                        kind = kind,
                        color = surfaceColor(),
                        alpha = surfaceAlpha(),
                        strength = strength(),
                        border = border,
                        source = source,
                        coords = position.coords,
                        simulatedScrim = glass.simulatedScrimAlpha,
                        borderStroke = borderStroke,
                        fadePaint = fadePaint,
                    )
                }
            },
        content = content,
    )
}

/**
 * 一块玻璃的全部绘制：取景（仅实时）→ 染色（模拟为底色 + 提亮染色两层）→ 微光 → 发丝边。
 *
 * 实时毛玻璃坐标还没就绪（首帧）时**整块不画**：宁可晚一帧出现，也不画一帧
 * 「清晰原件 + 薄纱」的半成品再跳成模糊。
 */
private fun DrawScope.drawGlass(
    scheme: ColorScheme,
    outline: Outline,
    kind: GlassKind,
    color: Color,
    alpha: Float,
    strength: Float,
    border: Boolean,
    source: BackdropState?,
    coords: LayoutCoordinates?,
    simulatedScrim: Float,
    borderStroke: Stroke,
    fadePaint: Paint,
) {
    val surface = alpha.coerceIn(0f, 1f)
    val presence = strength.coerceIn(0f, 1f)
    if (surface <= 0f || presence <= 0f) return

    val tint = surface
    val sample = if (kind == GlassKind.Real) {
        source?.sample(coords) ?: BackdropSample.Unavailable
    } else {
        null
    }
    if (sample is BackdropSample.Pending) return

    val dyed = scheme.glassColor(color, tint)

    // 整块淡入淡出：模糊、染色、高光、边一起乘强度，而不是只淡染色
    val fadeLayer = presence < 1f
    if (fadeLayer) {
        fadePaint.alpha = presence
        drawContext.canvas.saveLayer(
            Rect(0f, 0f, size.width, size.height),
            fadePaint,
        )
    }
    when (kind) {
        GlassKind.Simulated -> drawSimulatedSurface(color, dyed, tint, simulatedScrim)
        GlassKind.Real -> {
            if (sample is BackdropSample.Ready) drawBackdrop(sample)
            // Ready = 取景成功；Unavailable = 薄纱回退（只透不糊，染色撑住边界）
            drawRect(color = dyed.copy(alpha = tint))
        }
    }
    drawRect(brush = SheenBrush, alpha = glassSheen(tint))
    if (border) {
        drawOutline(
            outline = outline,
            color = scheme.outlineVariant.copy(alpha = glassBorder(tint)),
            style = borderStroke,
        )
    }

    if (fadeLayer) drawContext.canvas.restore()
}

/**
 * 模拟毛玻璃的两层合成：总不透明度严格等于 [tint]。
 *
 * - 底层「底色」：材质本色 × [scrim]，负责遮挡（越高越像磨砂近实底，观感来自参考假顶栏）；
 * - 顶层「提亮染色」：`glassColor` 往亮处抬过的染色，补足剩余不透明度（越低越像轻薄玻璃）。
 *
 * 两层按各自不透明度顺序叠加后的合成不透明度正好是 [tint]：
 * `a1 = tint * scrim`，`a2 = (tint - a1) / (1 - a1)`，
 * 所以透明度滑块两端仍然严格成立（0 = 完全不透明，100 = 完全透明）。
 */
private fun DrawScope.drawSimulatedSurface(
    color: Color,
    dyed: Color,
    tint: Float,
    scrim: Float,
) {
    val baseAlpha = (tint * scrim.coerceIn(0f, 1f)).coerceIn(0f, 1f)
    val topAlpha = if (baseAlpha >= 1f) {
        0f
    } else {
        ((tint - baseAlpha) / (1f - baseAlpha)).coerceIn(0f, 1f)
    }
    if (baseAlpha > 0f) drawRect(color = color, alpha = baseAlpha)
    if (topAlpha > 0f) drawRect(color = dyed, alpha = topAlpha)
}
