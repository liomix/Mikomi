package com.liomix.mikomi.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 卡片是假玻璃（不糊背后内容），所以敢让它透到底：
 * 0 = 实心，100% = 完全透明，卡片整块消失、只剩内容浮在页面上。
 */
fun cardAlpha(transparency: Float): Float = 1f - transparency.coerceIn(0f, 1f)

/**
 * 导航栏是真玻璃（背后有内容要糊），全透就失去「栏」的意义：
 * 透到 80% 为止，总留 0.2 的染色把栏的形状撑住。
 */
fun barAlpha(transparency: Float): Float =
    1f - transparency.coerceIn(0f, 1f) * 0.8f

@Immutable
data class GlassSpec(
    val cardAlpha: Float = 1f,
    val barAlpha: Float = 1f,
) {
    companion object {
        val Solid = GlassSpec()

        /** 设置里的百分比（0..100，越大越透）→ 两档 alpha，规则各自不同 */
        fun from(cardTransparency: Int, barTransparency: Int): GlassSpec = GlassSpec(
            cardAlpha = cardAlpha(cardTransparency / 100f),
            barAlpha = barAlpha(barTransparency / 100f),
        )
    }
}

val LocalGlass = staticCompositionLocalOf { GlassSpec.Solid }
