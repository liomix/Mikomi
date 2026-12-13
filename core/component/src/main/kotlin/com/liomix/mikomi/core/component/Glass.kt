package com.liomix.mikomi.core.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.graphics.Bitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import com.liomix.mikomi.core.designsystem.GlassRole
import com.liomix.mikomi.core.designsystem.Theme

/** 材质的固定档位：和 `Role` / `Elevation` 不同，这些是「材料本身」的属性，调用方调不了 */
object GlassDefaults {
    /**
     * 颗粒强度：3%。
     *
     * 磨砂玻璃不是一块干净的色板 —— 它有一层细密的噪点。我们这套画法里唯一「没有模糊」
     * 的地方就是薄纱玻璃，那点颗粒是它和「半透明色块」之间的差别。3% 刚好能看见，又不会脏。
     */
    const val Grain = 0.03f
}

/**
 * 颗粒贴图：64×64 的白点，随机 alpha，平铺。
 *
 * 只建一次（`by lazy`）：每次重组都画一遍的是一张 4KB 的位图，不是重新生成噪声。
 * 只加白点不加黑点：黑点在浅色底上会显脏，而白点在深浅两种主题里都读成「光落在表面」。
 */
private val GrainBrush: Brush by lazy {
    val size = 64
    val random = Random(seed = 7)
    val pixels = IntArray(size * size) { (random.nextInt(256) shl 24) or 0xFFFFFF }
    val bitmap = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

/**
 * 玻璃材质：半透明底 + 顶部微光 + 底部暗边 + 颗粒 + 1dp 发丝边，内容照常放在里面。
 *
 * ## 两种形态，同一个组件
 *
 * 有背景源（`LocalBackdrop`，见 [rememberBackdrop]）且系统支持 `RenderEffect` 时，
 * 这是**磨砂玻璃**：把背后那一段内容糊出来，再压一层很淡的染色。没有源、或 API < 31 时，
 * 退化成**薄纱玻璃**：只透不糊，靠更浓的染色把边界撑住。
 *
 * 分界不是「新旧」，而是**能不能拿到背后的内容**：`Modifier.blur` 只能糊自己那一层，
 * 玻璃本身是透明的，对它模糊等于糊空气 —— 所以必须先有人把内容录下来（[backdropSource]）。
 *
 * 染色跟着一起变：磨砂玻璃的对比由模糊给，染色只到 [BackdropDefaults.TintFactor]；
 * 薄纱玻璃没有模糊，染色就得浓。同一个 `role` 在两种设备上是同一块材料的两种厚薄，
 * 不是两种风格。
 *
 * ## 两个入口，按「谁来定多透」分
 * - [Glass] 收 `role`：**大多数情况用这个**，由 [GlassRole] 说明这块表层归哪一档 ——
 *   卡片和导航栏跟用户的透明度设置，浮层不跟。
 * - 收 `alpha` 的是机制层：只有「alpha 不来自设置」时才直接给数，
 *   比如设置页拖动滑杆时要用草稿值预览。
 *
 * [alpha] 只作用于底色的不透明度：圆角与描边不跟着透，否则一透边框就先消失。
 *
 * @param blur 要不要拿背后的内容做模糊。卡片默认**不用**：它背后就是页面底色，
 *   糊一块纯色和原样画它是同一张图，却要多一次离屏绘制。将来某张卡压在图上时再打开。
 * @param color 材质底色，默认取主题的 `surfaceContainer`。**压在固定浅色内容上的浮层**要换掉它：
 *   地图永远是浅色，深色主题下按主题取色就会得到一块深色薄片，那时白底才是对的
 *   （旧版的底部指示器就是这个理由写死了白）。
 */
@Composable
fun Glass(
    alpha: Float,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    border: Boolean = true,
    blur: Boolean = true,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val source = LocalBackdrop.current?.takeIf { blur && it.enabled && it.recording }

    // 自己的位置：图层记在源的坐标系里，取景要按两者的原点差反向平移。
    // 只在绘制阶段读它，所以底栏滑动时是「重绘」而不是「重组」
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val surface = alpha.coerceIn(0f, 1f)
    val tint = if (source != null) surface * BackdropDefaults.TintFactor else surface
    // 微光只在半透时最强：实心不需要，全透也不该留 —— 否则「完全透明」还剩一层白雾
    val sheen = Brush.verticalGradient(
        0f to Color.White.copy(alpha = 0.10f * tint * (1f - tint) * 4f),
        0.45f to Color.Transparent,
    )
    // 底边压一点暗：只有顶部高光时，这块东西像「被灯照着的一块板」；
    // 补上底部的暗，才像一片有厚度的玻璃 —— 光从上面来，下缘自然会沉一点
    val shade = Brush.verticalGradient(
        0.62f to Color.Transparent,
        1f to Color.Black.copy(alpha = 0.06f * tint),
    )

    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (source != null) {
                    Modifier
                        .onGloballyPositioned { coords = it }
                        .blurredBackdrop(source) { coords }
                } else {
                    Modifier
                },
            )
            .background(color = color.copy(alpha = tint))
            .background(brush = sheen)
            .background(brush = shade)
            // 颗粒：磨砂的「牙」。表面太干净时，放大看就是一块色块；撒一层噪声才像材料。
            // 薄纱玻璃尤其需要它 —— 没有模糊的时候，这点颗粒是唯一能摸到的质感
            .then(
                if (tint > 0f) {
                    Modifier.drawBehind {
                        drawRect(
                            brush = GrainBrush,
                            alpha = GlassDefaults.Grain * tint,
                        )
                    }
                } else {
                    Modifier
                },
            )
            .then(
                if (border) {
                    Modifier.border(
                        width = 1.dp,
                        // 描边跟着材质一起淡：否则卡片透没了还留一个空心描边框
                        color = scheme.outlineVariant.copy(alpha = 0.6f * tint),
                        shape = shape,
                    )
                } else {
                    Modifier
                },
            ),
        content = content,
    )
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
 * 卡片不参与模糊的理由见 [Glass] 的 `blur` 参数。
 */
@Composable
fun Glass(
    role: GlassRole,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    border: Boolean = true,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable BoxScope.() -> Unit = {},
) {
    Glass(
        alpha = Theme.glass.alphaOf(role),
        modifier = modifier,
        shape = shape,
        border = border,
        blur = role != GlassRole.Card,
        color = color,
        content = content,
    )
}
