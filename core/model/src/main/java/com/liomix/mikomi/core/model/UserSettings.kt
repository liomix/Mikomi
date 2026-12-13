package com.liomix.mikomi.core.model

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val preferredQuality: VideoQuality = VideoQuality.Auto,
    val subtitleLanguage: String = "zh-Hans",
    val preferWifiOnly: Boolean = true,
)

enum class ThemeMode { System, Light, Dark }

enum class VideoQuality(val label: String) {
    Auto("自动"),
    Q1080("1080P"),
    Q720("720P"),
    Q480("480P"),
}
