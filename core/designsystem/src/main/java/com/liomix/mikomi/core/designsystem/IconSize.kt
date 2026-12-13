package com.liomix.mikomi.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 图标尺寸不跟字号走，跟「出现在哪」走：
 * 正文内联 16、按钮与行尾 20、导航与顶栏 24、空状态与头图 32。
 *
 * 值是 Dp 的 value class，所以 `IconSize.Large` 能直接当尺寸用，
 * 又不至于和普通 Dp 混着传（编译器分得清）。
 */
@Immutable
@JvmInline
value class IconSize(val dp: Dp) {
    companion object {
        val Small = IconSize(16.dp)
        val Medium = IconSize(20.dp)
        val Large = IconSize(24.dp)
        val XLarge = IconSize(32.dp)
    }
}

val LocalIconSize = staticCompositionLocalOf { IconSize.Medium }
