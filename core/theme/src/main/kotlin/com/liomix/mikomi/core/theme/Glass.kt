package com.liomix.mikomi.core.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.model.DefaultBlurRadius
import com.liomix.mikomi.core.model.DefaultSimulatedScrim
import com.liomix.mikomi.core.model.MaxBlurRadius

/**
 * 玻璃材质的绘制令牌：饱和、微光、描边、浮层与模拟的固定档位。
 *
 * 与 [GlassSpec]（用户设置能改的观感档位）分开：那边由设置页写入，这边是画一块玻璃本身
 * 的固定参数，全 App 只在这里写一次。
 */
object GlassDefaults {
    /**
     * 饱和度：1.3。模糊本身会把颜色搅匀、看起来发灰 —— 这是「蒙了层雾」和「透过玻璃看」
     * 的区别所在。提一点饱和，背后那块才像是在玻璃后面**亮着**，而不是被盖住。
     */
    const val Saturation = 1.3f

    /** 顶部微光：半透时最强，实心不需要、全透也不该留一层白雾 */
    const val SheenAlpha = 0.10f

    /** 发丝描边跟着染色一起淡：否则卡片透没了还留一个空心描边框 */
    const val BorderAlpha = 0.6f

    /** 模拟毛玻璃的底色不透明度默认值：0.95（参考参考项目假顶栏的近实底口径） */
    const val ScrimAlpha = 0.95f

    /**
     * 浮层档的染色不透明度：0.55，恒定不跟设置。
     *
     * 这是**下界**不是口味 —— 再低就压不住深色海报，浅色主题下的字会糊在图上；
     * 再高又和实心没差别，看不出是玻璃。
     */
    const val OverlayAlpha = 0.55f

    /** 头图控件浮在图片上时的染色不透明度：0.38，比浮层档更透，图片从下面透出来 */
    const val OverImageAlpha = 0.38f
}

/**
 * 透明度百分比 → 染色不透明度：两端严格对齐 —— 0% = 完全不透明（alpha 1），
 * 100% = 完全透明（alpha 0）。卡片与实时毛玻璃同一把尺子，不再各自打折或封顶。
 */
private fun transparencyAlpha(transparency: Float): Float = 1f - transparency.coerceIn(0f, 1f)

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

/** 顶部微光：半透时最强，实心（没有透感）与全透（不该留白雾）都归零 */
fun glassSheen(tint: Float): Float {
    val t = tint.coerceIn(0f, 1f)
    return GlassDefaults.SheenAlpha * t * (1f - t) * 4f
}

/** 发丝描边跟着染色一起淡：否则卡片透没了还留一个空心描边框 */
fun glassBorder(tint: Float): Float = GlassDefaults.BorderAlpha * tint.coerceIn(0f, 1f)

/**
 * 玻璃的归属：底色取哪一层、透明度由哪份设置说了算。
 *
 * 两个设置（模拟毛玻璃 / 实时毛玻璃）是**用户对整屏观感的偏好**，只管「背后有页面底色托底」的表层：
 * 卡片透到 0 也不影响读，因为字仍压在页面底色上；底栏、顶栏同属实时毛玻璃一档。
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

/**
 * 玻璃的实现形态（真 / 假）：
 * - [Real]：实时毛玻璃，取背后内容做模糊；拿不到背景源时自动退回薄纱（只透不糊）；
 * - [Simulated]：模拟毛玻璃，不取景，用「材质底色 + 提亮染色」两层合成出毛玻璃观感。
 *
 * 默认由归属决定：[GlassRole.Card] 走模拟，[GlassRole.Bar] / [GlassRole.Overlay] 走实时；
 * 调用方需要特例时（比如地图上的指示器：浮层归属但不要取景）再显式指定。
 */
enum class GlassKind {
    Real,
    Simulated,
}

/** 归属对应的默认形态：卡片是模拟毛玻璃，栏与浮层是实时毛玻璃 */
val GlassRole.defaultKind: GlassKind
    get() = when (this) {
        GlassRole.Card -> GlassKind.Simulated
        GlassRole.Bar, GlassRole.Overlay -> GlassKind.Real
    }

/** 玻璃归属对应的层底色：卡片取 `card`、导航栏取 `bar`、浮层取 `overlay` */
fun Layer.colorOf(role: GlassRole): Color = when (role) {
    GlassRole.Card -> card
    GlassRole.Bar -> bar
    GlassRole.Overlay -> overlay
}

/**
 * 玻璃的两套配置，对应设置页里的两组：
 * - 实时毛玻璃：背后内容实时模糊（底栏、顶栏）—— [barAlpha] 透明度 + [blurRadius] 模糊半径；
 * - 模拟毛玻璃：不是真实模糊，靠透明度 + 底色不透明度模拟毛玻璃观感（卡片）——
 *   [cardAlpha] 透明度 + [simulatedScrimAlpha] 底色不透明度。
 */
@Immutable
data class GlassSpec(
    val cardAlpha: Float = 1f,
    val barAlpha: Float = 1f,
    /** 实时毛玻璃的模糊半径：0 = 不糊（只剩薄纱），默认 12dp */
    val blurRadius: Dp = DefaultBlurRadius.dp,
    /** 模拟毛玻璃的底色不透明度：在总不透明度里有多大比例由材质本色承担，默认 [GlassDefaults.ScrimAlpha] */
    val simulatedScrimAlpha: Float = GlassDefaults.ScrimAlpha,
) {
    /** 按归属取不透明度：两种设置只管前两档，浮层恒定 */
    fun alphaOf(role: GlassRole): Float = when (role) {
        GlassRole.Card -> cardAlpha
        GlassRole.Bar -> barAlpha
        GlassRole.Overlay -> GlassDefaults.OverlayAlpha
    }

    companion object {
        val Solid = GlassSpec()

        /**
         * 设置里的值 → 玻璃配置：各类透明度 0..100（越大越透 / 越强按各自语义）、
         * 模糊半径 0..[MaxBlurRadius] dp。
         */
        fun from(
            cardTransparency: Int,
            barTransparency: Int,
            blurRadius: Int = DefaultBlurRadius,
            simulatedScrim: Int = DefaultSimulatedScrim,
        ): GlassSpec = GlassSpec(
            cardAlpha = transparencyAlpha(cardTransparency / 100f),
            barAlpha = transparencyAlpha(barTransparency / 100f),
            blurRadius = blurRadius.coerceIn(0, MaxBlurRadius).dp,
            simulatedScrimAlpha = simulatedScrim.coerceIn(0, 100) / 100f,
        )
    }
}

/**
 * 模拟毛玻璃的底色策略（令牌）：
 * - [Theme]：主题色控制 —— 底色取当前主题材质本色，随日/夜与色相走（默认）；
 * - [Inverse]：反相黑白 —— 日间黑底、夜间白底，不跟主题色相与明暗底色走，
 *   适合背后内容不可控、需要绝对对比的浮层（如 Toast）。
 *   它只决定**底色**；内容色是否跟着反相由调用方决定（用 [contentColor] 就是配套反相，
 *   想要「黑白底 + 主题色内容」就不用它，自己给主题色）。
 */
enum class SimulatedGlassTint {
    Theme,
    Inverse,
}

/**
 * 按令牌把「主题材质本色」解析成最终底色：
 * 主题档原样返回；反相档忽略传入色，直接按当前明暗给绝对黑 / 白。
 */
@Composable
@ReadOnlyComposable
fun SimulatedGlassTint.surfaceColor(themeColor: Color): Color = when (this) {
    SimulatedGlassTint.Theme -> themeColor
    SimulatedGlassTint.Inverse -> if (Theme.isDark) Color.White else Color.Black
}

/**
 * 与 [surfaceColor] 配套的内容色（文字 / 图标）：
 * 主题档沿用调用方给的主题内容色；反相档日间白、夜间黑。
 */
@Composable
@ReadOnlyComposable
fun SimulatedGlassTint.contentColor(themeContent: Color): Color = when (this) {
    SimulatedGlassTint.Theme -> themeContent
    SimulatedGlassTint.Inverse -> if (Theme.isDark) Color.Black else Color.White
}

val LocalGlass = staticCompositionLocalOf { GlassSpec.Solid }
