package com.liomix.mikomi.core.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.designsystem.GlassRole
import com.liomix.mikomi.core.designsystem.Theme

/**
 * 玻璃材质：半透明底 + 顶部微光 + 1dp 发丝边，内容照常放在里面。
 *
 * 这是「假玻璃」—— 不糊背后的内容，只把底色让出来。
 * 真模糊需要一个能拿到背景层的组合（`BackdropGlass` 那种形态），
 * 现在没有内容从卡片或底栏后面过的场景，先不做；两者共用同一套 alpha、
 * 圆角、描边，将来补真玻璃时看起来是同一块材料，不是另一种风格。
 *
 * ## 两个入口，按「谁来定多透」分
 * - [Glass] 收 `role`：**大多数情况用这个**，由 [GlassRole] 说明这块表层归哪一档 ——
 *   卡片和导航栏跟用户的透明度设置，浮层不跟。
 * - 这个收 `alpha` 的是机制层：只有「alpha 不来自设置」时才直接给数，
 *   比如设置页拖动滑杆时要用草稿值预览。
 *
 * [alpha] 只作用于底色的不透明度：圆角与描边不跟着透，否则一透边框就先消失。
 */
@Composable
fun Glass(
    alpha: Float,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    border: Boolean = true,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val surface = alpha.coerceIn(0f, 1f)
    // 微光只在半透时最强：实心不需要，全透也不该留 —— 否则「完全透明」还剩一层白雾
    val sheen = Brush.verticalGradient(
        0f to Color.White.copy(alpha = 0.10f * surface * (1f - surface) * 4f),
        0.45f to Color.Transparent,
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(color = scheme.surfaceContainer.copy(alpha = surface))
            .background(brush = sheen)
            .then(
                if (border) {
                    Modifier.border(
                        width = 1.dp,
                        // 描边跟着材质一起淡：否则卡片透没了还留一个空心描边框
                        color = scheme.outlineVariant.copy(alpha = 0.6f * surface),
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
 * 按归属取不透明度：卡片与导航栏跟用户的透明度设置走，浮层恒定。
 *
 * ```kotlin
 * Glass(role = GlassRole.Overlay, shape = CircleShape) { … }   // 浮在图上，不跟设置
 * ```
 *
 * 浮层的 [alpha] 之所以不给用户调，不是因为它特殊，而是因为它背后是不可控的内容 ——
 * 卡片透到 0 还有页面底色托着，浮层透到 0 就什么也没有了。这一条写在 [GlassSpec] 里。
 */
@Composable
fun Glass(
    role: GlassRole,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    border: Boolean = true,
    content: @Composable BoxScope.() -> Unit = {},
) {
    Glass(
        alpha = Theme.glass.alphaOf(role),
        modifier = modifier,
        shape = shape,
        border = border,
        content = content,
    )
}
