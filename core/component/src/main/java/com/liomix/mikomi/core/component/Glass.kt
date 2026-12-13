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

/**
 * 玻璃材质：半透明底 + 顶部微光 + 1dp 发丝边，内容照常放在里面。
 *
 * 这是「假玻璃」—— 不糊背后的内容，只把底色让出来。
 * 真模糊需要一个能拿到背景层的组合（`BackdropGlass` 那种形态），
 * 现在没有内容从卡片或底栏后面过的场景，先不做；两者共用同一套 alpha、
 * 圆角、描边，将来补真玻璃时看起来是同一块材料，不是另一种风格。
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
