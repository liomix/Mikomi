package com.liomix.mikomi.core.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 跨组件共用的基础尺寸：发丝线宽与最小触控高度。
 * 只放「多个组件必须同一个数」的值，组件自己的造型参数留在各自的 Defaults。
 */
@Immutable
data class Dimension(
    /** 发丝描边 / 分隔线：玻璃边、聚焦框、轨道框共用 */
    val hairline: Dp = 1.dp,
    /** 可点区域下限：标签、开关、栏高等触控件共用 */
    val minTouchTarget: Dp = 48.dp,
) {
    companion object {
        val Default = Dimension()
    }
}

val LocalDimension = staticCompositionLocalOf { Dimension.Default }
