package com.liomix.mikomi.core.model

/**
 * 主题色相：0..359，只决定「是什么颜色」，明暗由主题的浅色/深色两套色板负责。
 *
 * 放在 model 而不是设计系统里，是因为它要被 DataStore 持久化；
 * 设计系统的 `Hue.Default` 直接引用这个常量，避免两处各写一个 165。
 */
const val DefaultAccentHue = 165

/** 实时毛玻璃的默认模糊半径（dp），对应参考顶栏的 12dp */
const val DefaultBlurRadius = 12

/** 实时毛玻璃的模糊半径上限（dp）：默认为两倍 */
const val MaxBlurRadius = 24

/** 模拟毛玻璃的底色不透明度默认值（0..100），对应参考顶栏假毛玻璃的近实底 0.95 */
const val DefaultSimulatedScrim = 95

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val accentHue: Int = DefaultAccentHue,
    /** 卡片玻璃的透明度，0..100，越大越透 */
    val cardTransparency: Int = 0,
    /**
     * 实时毛玻璃（底栏、顶栏）的透明度，0..100：0 = 完全不透明，100 = 完全透明。
     * 默认 40 → 染色不透明度 0.6，保留磨砂玻璃透出模糊底色的观感
     */
    val barTransparency: Int = 40,
    /** 实时毛玻璃的模糊半径（dp），0 = 不糊（只剩薄纱），默认 12dp */
    val blurRadius: Int = DefaultBlurRadius,
    /** 模拟毛玻璃的底色不透明度，0..100（参考顶栏假毛玻璃 LegacyScrimAlpha = 0.95） */
    val simulatedScrim: Int = DefaultSimulatedScrim,
    /** 轮播图隐藏标题，默认开启 */
    val hideCarouselTitle: Boolean = true,
    /** 上划显示顶栏控件：默认开启，顶栏模糊后才显示头像和搜索框 */
    val showTopBarControlsOnScroll: Boolean = true,
    /** 页面转场动效：默认（层级轻推 + 平级交叉淡化）或全局淡入淡出 */
    val pageMotion: PageMotion = PageMotion.Default,
    val preferredQuality: VideoQuality = VideoQuality.Auto,
    val subtitleLanguage: String = "zh-Hans",
    val preferWifiOnly: Boolean = true,
    /** 弹幕全局设置：播放页开关、弹幕设置面板与设置页共用 */
    val danmaku: DanmakuSettings = DanmakuSettings(),
)

/** 页面转场动效选项 */
enum class PageMotion(val label: String) {
    /** 层级进入轻推 + 平级交叉淡化 */
    Default("轻推过渡"),

    /** 所有页面切换统一用淡入淡出 */
    Fade("淡入淡出"),
}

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
