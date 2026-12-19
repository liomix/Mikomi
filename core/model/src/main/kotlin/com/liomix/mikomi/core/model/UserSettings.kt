package com.liomix.mikomi.core.model

/**
 * 主题色相：0..359，只决定「是什么颜色」，明暗由主题的浅色/深色两套色板负责。
 *
 * 放在 model 而不是设计系统里，是因为它要被 DataStore 持久化；
 * 设计系统的 `Hue.Default` 直接引用这个常量，避免两处各写一个 165。
 */
const val DefaultAccentHue = 165

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val accentHue: Int = DefaultAccentHue,
    /** 卡片玻璃的透明度，0..100，越大越透 */
    val cardTransparency: Int = 0,
    /** 底栏玻璃的透明度，0..100，越大越透 */
    val barTransparency: Int = 0,
    /** 磨砂强度，0..100。0 = 不糊（只剩薄纱），越大背后的内容越糊 */
    val blurStrength: Int = 50,
    /** 轮播图隐藏标题，默认开启 */
    val hideCarouselTitle: Boolean = true,
    /** 上划显示顶栏控件：默认开启，顶栏模糊后才显示头像和搜索框 */
    val showTopBarControlsOnScroll: Boolean = true,
    val preferredQuality: VideoQuality = VideoQuality.Auto,
    val subtitleLanguage: String = "zh-Hans",
    val preferWifiOnly: Boolean = true,
)

enum class ThemeMode(val label: String) {
    System("跟随系统"),
    Light("浅色"),
    Dark("深色"),
}

enum class VideoQuality(val label: String) {
    Auto("自动"),
    Q1080("1080P"),
    Q720("720P"),
    Q480("480P"),
}
