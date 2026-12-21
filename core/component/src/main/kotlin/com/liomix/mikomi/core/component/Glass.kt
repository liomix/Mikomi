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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.designsystem.GlassRole
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.core.designsystem.colorOf
import com.liomix.mikomi.core.designsystem.glassBorder
import com.liomix.mikomi.core.designsystem.glassColor
import com.liomix.mikomi.core.designsystem.glassSheen

/**
 * 玻璃自己的坐标。
 *
 * 必须是快照状态，而且要用 `neverEqualPolicy`：`onGloballyPositioned` 回调每次都传
 * **同一个** `LayoutCoordinates` 实例，只是内部位置变了；默认的结构相等策略会认为值没变、
 * 不发失效通知，绘制就永远停在第一帧的平移量上（底栏滑入时采样窗口错位到屏幕外，只有
 * 顶部一条有糊/干脆还是清楚的）。绘制阶段读它，位置变化只让绘制失效，不触发重组。
 */
private class GlassPosition {
    var coords by mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy())
}

/**
 * 玻璃材质：取景 + 半透明染色 + 顶部微光 + 1dp 发丝边，内容照常放在里面。
 *
 * ## 两种形态，同一块材料
 *
 * 有背景源（`LocalBackdrop`，见 [rememberBackdrop]）且系统支持 `RenderEffect` 时，
 * 这是**磨砂玻璃**：把背后那一段内容糊出来，再压一层很淡的染色。没有源、在源内部、
 * 或 API < 31 时，退化成**薄纱玻璃**：只透不糊，靠更浓的染色把边界撑住。
 *
 * 分界不是「新旧」，而是**能不能拿到背后的内容**：`Modifier.blur` 只能糊自己那一层，
 * 玻璃本身是透明的，对它模糊等于糊空气 —— 所以必须先有人把内容录下来（[backdropSource]）。
 * 能不能取景由 `BackdropState.sample` 统一回答（真 / 等坐标 / 薄纱），这里不再自己判断。
 *
 * 两种形态的参数差异都在 designsystem：`glassSheen`、`glassBorder`；染色不透明度直接取
 * `alpha`（0% 不透明、100% 完全透明，两端严格对齐）。这个文件只按令牌把玻璃画出来。
 *
 * ## 两个入口，按「谁来定多透」分
 * - [Glass] 收 `role`：**大多数情况用这个**，由 [GlassRole] 说明这块表层归哪一档 ——
 *   卡片和导航栏跟用户的透明度设置，浮层不跟。
 * - 收 `alpha` 的是机制层：只有「alpha 不来自设置」时才直接给数，
 *   比如设置页拖动滑杆时要用草稿值预览。
 *
 * [alpha] 只作用于底色的不透明度：圆角与描边不跟着透，否则一透边框就先消失。
 * 整块淡入淡出（如顶栏随滚动显现）用 [strength]：它在绘制阶段读取，0 时整块不画，
 * 模糊也跟着一起淡入，不会先出现一层清晰薄纱再突然变糊。
 *
 * @param blur 要不要拿背后的内容做模糊。卡片默认**不用**：它背后就是页面底色，
 *   糊一块纯色和原样画它是同一张图，却要多一次离屏绘制。将来某张卡压在图上时再打开。
 * @param color 材质底色，默认取 `layer.card`。**压在固定浅色内容上的浮层**要换掉它：
 *   地图永远是浅色，深色主题下按主题取色就会得到一块深色薄片，那时白底才是对的
 *   （旧版的底部指示器就是这个理由写死了白）。
 *   半透时底色按「越透越亮」往亮处抬（浅色 → 白，深色 → `surfaceBright`），
 *   否则跟页面底色混出来是一层脏灰，见 [com.liomix.mikomi.core.designsystem.glassColor]。
 */
@Composable
fun Glass(
    alpha: Float,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    border: Boolean = true,
    blur: Boolean = true,
    color: Color = Theme.layer.card,
    content: @Composable BoxScope.() -> Unit = {},
) {
    Glass(
        alpha = { alpha },
        modifier = modifier,
        shape = shape,
        border = border,
        blur = blur,
        color = color,
        content = content,
    )
}

/**
 * 动态强度的 [Glass]：`alpha` 与 `strength` 都在绘制阶段求值，逐帧变化只重绘、不重组。
 *
 * @param alpha 染色不透明度；变化只改染色深浅，模糊强度恒定
 * @param strength 整块强度；0 时整块不画，用于滚动渐显这类整块淡入淡出
 */
@Composable
fun Glass(
    alpha: () -> Float,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    border: Boolean = true,
    blur: Boolean = true,
    color: Color = Theme.layer.card,
    strength: () -> Float = { 1f },
    content: @Composable BoxScope.() -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val glass = Theme.glass
    val source = LocalBackdrop.current?.takeIf { blur && !LocalInsideBackdropSource.current }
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
            .drawBehind {
                drawGlass(
                    scheme = scheme,
                    shape = shape,
                    color = color,
                    alpha = alpha(),
                    strength = strength(),
                    border = border,
                    source = source,
                    coords = position.coords,
                    simulatedScrim = glass.simulatedScrimAlpha,
                )
            },
        content = content,
    )
}

/**
 * 一块玻璃的全部绘制：模糊取景 → 染色 → 微光 → 发丝边。
 *
 * 坐标还没就绪（首帧）且需要真模糊时**整块不画**：宁可晚一帧出现，也不画一帧
 * 「清晰原件 + 薄纱」的半成品再跳成模糊。
 */
private fun DrawScope.drawGlass(
    scheme: ColorScheme,
    shape: Shape,
    color: Color,
    alpha: Float,
    strength: Float,
    border: Boolean,
    source: BackdropState?,
    coords: LayoutCoordinates?,
    simulatedScrim: Float,
) {
    val surface = alpha.coerceIn(0f, 1f)
    val presence = strength.coerceIn(0f, 1f)
    if (surface <= 0f || presence <= 0f) return

    // 真 / 假毛玻璃在这里分流：Ready = 取景；Unavailable = 薄纱；Pending = 先整块不画
    val sample = source?.sample(coords) ?: BackdropSample.Unavailable
    if (sample is BackdropSample.Pending) return
    val blurred = sample is BackdropSample.Ready

    // 染色不透明度就是 alpha 本身：透明度 0 = 完全不透明，100 = 完全透明
    val tint = surface
    val dyed = scheme.glassColor(color, tint)
    val sheen = Brush.verticalGradient(
        0f to Color.White.copy(alpha = glassSheen(tint)),
        0.45f to Color.Transparent,
    )

    // 整块淡入淡出：模糊、染色、高光、边一起乘强度，而不是只淡染色
    val fadeLayer = presence < 1f
    if (fadeLayer) {
        drawContext.canvas.saveLayer(
            Rect(0f, 0f, size.width, size.height),
            Paint().apply { this.alpha = presence },
        )
    }
    if (sample is BackdropSample.Ready) drawBackdrop(sample)

    // 模拟毛玻璃的底色不透明度只作为底色自身透明度的下限（参考假毛玻璃口径）；
    // 主题层底色都是不透明的，此时最终不透明度就等于 tint，透明度滑块两端严格对齐
    val paintAlpha = if (blurred) {
        tint
    } else {
        (tint * maxOf(color.alpha, simulatedScrim)).coerceIn(0f, 1f)
    }
    drawRect(color = dyed.copy(alpha = paintAlpha))
    drawRect(brush = sheen)
    if (border) {
        drawOutline(
            outline = shape.createOutline(size, layoutDirection, this),
            color = scheme.outlineVariant.copy(alpha = glassBorder(tint)),
            style = Stroke(width = 1.dp.toPx()),
        )
    }

    if (fadeLayer) drawContext.canvas.restore()
}

/**
 * 按归属取不透明度与模糊：卡片与导航栏跟用户的透明度设置走，浮层恒定。
 *
 * ```kotlin
 * Glass(role = GlassRole.Overlay, shape = CircleShape) { … }   // 浮在图上，不跟设置
 * ```
 *
 * 浮层那档之所以不给用户调，不是因为它特殊，而是因为它背后不可控 ——
 * 卡片透到 0 还有页面底色托着，浮层透到 0 就什么也没有了。这一条写在 `GlassSpec` 里。
 * 卡片默认不参与模糊（背后是页面底色），但压在图上时可以显式传 `blur = true`。
 */
@Composable
fun Glass(
    role: GlassRole,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    border: Boolean = true,
    blur: Boolean = role != GlassRole.Card,
    color: Color? = null,
    strength: () -> Float = { 1f },
    content: @Composable BoxScope.() -> Unit = {},
) {
    val alpha = Theme.glass.alphaOf(role)
    Glass(
        alpha = { alpha },
        modifier = modifier,
        shape = shape,
        border = border,
        blur = blur,
        // 不指定底色就按归属取层：卡片 layer.card、导航栏 layer.bar、浮层 layer.overlay
        color = color ?: Theme.layer.colorOf(role),
        strength = strength,
        content = content,
    )
}
