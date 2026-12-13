package com.liomix.mikomi.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * 圆角只按「元素体量」分档，不按「好看」分档：
 * 体量越大圆角越大，小控件用大圆角会显得比重失衡。
 *
 * 卡片走 medium(12)，整屏大图走 extraLarge(24)，按钮走 small(8)。
 */
internal val defaultShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)
