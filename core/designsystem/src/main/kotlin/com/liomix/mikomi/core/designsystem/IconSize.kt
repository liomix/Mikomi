package com.liomix.mikomi.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 图标尺寸不跟字号走，跟「出现在哪」走：
 * 正文内联 16、次要行尾 20、**默认 24**、空状态与头图 32。
 *
 * 只有矢量图标用它。Lottie 不进这套档位：它的可见大小由素材内部留白决定，
 * 给个档位名等于替素材撒谎，所以 `LottieIcon` 直接收 Dp。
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

val LocalIconSize = staticCompositionLocalOf { IconSize.Large }
