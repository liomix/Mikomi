package com.liomix.mikomi.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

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

/**
 * 越透越亮：染色的底色跟着透明度往亮处抬，而不是原样淡出。
 *
 * 只降 alpha 时，半透中途看到的是「卡片色 + 页面底色」的灰混合 —— 变淡的同时也发闷发脏；
 * 底色同步往亮处走（浅色 → 白，深色 → `surfaceBright`），全程都是清爽的。
 * 已经比亮档还亮的底色（比如地图上写死的白）不往回拉。
 *
 * @param color 材质本色，一般传 `surfaceContainer`
 * @param tint 染色层的实际不透明度：1 = 原样用本色，0 = 抬到最亮
 */
fun ColorScheme.glassColor(color: Color, tint: Float): Color {
    val amount = 1f - tint.coerceIn(0f, 1f)
    if (amount == 0f) return color
    val bright = if (background.luminance() < 0.5f) surfaceBright else Color.White
    if (color.luminance() >= bright.luminance()) return color
    return lerp(color, bright, amount)
}

/**
 * 玻璃的归属：这块表层的底色有多透，由谁说了算。
 *
 * 两个设置（卡片 / 导航栏）是**用户对整屏观感的偏好**，只管「背后有页面底色托底」的表层：
 * 卡片透到 0 也不影响读，因为字仍压在页面底色上；导航栏最多透到 80%，因为总留一层染色
 * 把「栏」这个形状撑住。
 *
 * 浮层背后是不可控的内容（海报 / 视频 / 地图），透多少不是口味而是**可读性下界** ——
 * 所以它恒定、不跟设置，也不该被 [GlassSpec.from] 影响。
 *
 * 用玻璃的地方都必须回答一次「我算哪一种」，这就是它存在的理由：
 * 让「跟不跟设置」变成写代码时就看得见的选择，而不是某个默认值悄悄带进来的。
 */
enum class GlassRole {
    Card,
    Bar,
    Overlay,
}

@Immutable
data class GlassSpec(
    val cardAlpha: Float = 1f,
    val barAlpha: Float = 1f,
) {
    /** 按归属取不透明度：两种设置只管前两档，浮层恒定 */
    fun alphaOf(role: GlassRole): Float = when (role) {
        GlassRole.Card -> cardAlpha
        GlassRole.Bar -> barAlpha
        GlassRole.Overlay -> OverlayAlpha
    }

    companion object {
        /**
         * 浮层的不透明度：0.92。
         *
         * 这是**下界**不是口味 —— 假玻璃只靠底色撑对比，再低就压不住深色海报，
         * 浅色主题下的字会糊在图上；再高又和实心没差别，看不出是玻璃。
         * 等真模糊做出来、背后那层被糊掉之后，这一档才谈得上往下走：
         * 那种低不透明度是模糊给的，不是染色给的。
         *
         * 所以它是常量而不是设置项 —— 用户调不动它，因为它管的不是审美。
         */
        const val OverlayAlpha = 0.92f

        val Solid = GlassSpec()

        /** 设置里的百分比（0..100，越大越透）→ 两档 alpha，规则各自不同 */
        fun from(cardTransparency: Int, barTransparency: Int): GlassSpec = GlassSpec(
            cardAlpha = cardAlpha(cardTransparency / 100f),
            barAlpha = barAlpha(barTransparency / 100f),
        )
    }
}

val LocalGlass = staticCompositionLocalOf { GlassSpec.Solid }
