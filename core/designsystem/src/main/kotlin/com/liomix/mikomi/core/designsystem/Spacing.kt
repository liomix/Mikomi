package com.liomix.mikomi.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 间距只有一档比例：4dp 起步，每一档都是上一档的约 1.5 倍。
 *
 * 页面里不再出现裸 `dp`（除了图标尺寸和描边），一律从这里取 ——
 * 这样「同一屏里三种不同的 16dp」这类事故不会发生。
 */
@Immutable
data class Spacing(
    val none: Dp = 0.dp,
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    val xxxl: Dp = 48.dp,
) {
    companion object {
        val Default = Spacing()
    }
}

val LocalSpacing = staticCompositionLocalOf { Spacing.Default }
