package com.liomix.mikomi.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.liomix.mikomi.core.model.DanmakuDisplayArea
import com.liomix.mikomi.core.model.DanmakuSettings
import com.liomix.mikomi.core.model.DefaultAccentHue
import com.liomix.mikomi.core.model.DefaultBlurRadius
import com.liomix.mikomi.core.model.DefaultDanmakuFontScale
import com.liomix.mikomi.core.model.DefaultDanmakuOpacity
import com.liomix.mikomi.core.model.DefaultDanmakuSpeedScale
import com.liomix.mikomi.core.model.DefaultSimulatedScrim
import com.liomix.mikomi.core.model.MaxBlurRadius
import com.liomix.mikomi.core.model.MaxDanmakuFontScale
import com.liomix.mikomi.core.model.MaxDanmakuOpacity
import com.liomix.mikomi.core.model.MaxDanmakuSpeedScale
import com.liomix.mikomi.core.model.MinDanmakuFontScale
import com.liomix.mikomi.core.model.MinDanmakuOpacity
import com.liomix.mikomi.core.model.MinDanmakuSpeedScale
import com.liomix.mikomi.core.model.PageMotion
import com.liomix.mikomi.core.model.ThemeMode
import com.liomix.mikomi.core.model.UserSettings
import com.liomix.mikomi.core.model.VideoQuality
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@Singleton
class UserSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    @ApplicationScope scope: CoroutineScope,
) {

    /**
     * 进程内唯一一份热设置流：每个页面新建的 ViewModel 拿 [StateFlow.value] 当初始值，
     * 进页面第一帧就是真实设置，不会再先按默认色相/明暗画一帧再跳回（主题页看起来像变了色）。
     */
    val settings: StateFlow<UserSettings> = dataStore.data
        .catch { throwable ->
            if (throwable is IOException) emit(emptyPreferences()) else throw throwable
        }
        .map { preferences ->
            UserSettings(
                themeMode = preferences[Keys.THEME_MODE].toThemeMode(),
                accentHue = preferences[Keys.ACCENT_HUE] ?: DefaultAccentHue,
                cardTransparency = preferences[Keys.CARD_TRANSPARENCY] ?: 0,
                barTransparency = preferences[Keys.BAR_TRANSPARENCY] ?: 40,
                // 旧版存的是 0..100 的「磨砂强度」（50 → 12dp）：没写过新键时按比例迁过来
                blurRadius = preferences[Keys.BLUR_RADIUS]
                    ?: preferences[Keys.BLUR_STRENGTH]?.let {
                        (it.coerceIn(0, 100) / 50f * DefaultBlurRadius).toInt()
                    }
                    ?: DefaultBlurRadius,
                simulatedScrim = preferences[Keys.SIMULATED_SCRIM] ?: DefaultSimulatedScrim,
                hideCarouselTitle = preferences[Keys.HIDE_CAROUSEL_TITLE] ?: true,
                showTopBarControlsOnScroll = preferences[Keys.SHOW_TOP_BAR_CONTROLS_ON_SCROLL] ?: true,
                pageMotion = preferences[Keys.PAGE_MOTION].toPageMotion(),
                preferredQuality = preferences[Keys.QUALITY].toQuality(),
                subtitleLanguage = preferences[Keys.SUBTITLE_LANGUAGE] ?: "zh-Hans",
                preferWifiOnly = preferences[Keys.WIFI_ONLY] ?: true,
                danmaku = DanmakuSettings(
                    enabled = preferences[Keys.DANMAKU_ENABLED] ?: true,
                    opacity = preferences[Keys.DANMAKU_OPACITY] ?: DefaultDanmakuOpacity,
                    fontScale = preferences[Keys.DANMAKU_FONT_SCALE] ?: DefaultDanmakuFontScale,
                    speedScale = preferences[Keys.DANMAKU_SPEED_SCALE] ?: DefaultDanmakuSpeedScale,
                    displayArea = preferences[Keys.DANMAKU_DISPLAY_AREA].toDanmakuDisplayArea(),
                    showScroll = preferences[Keys.DANMAKU_SHOW_SCROLL] ?: true,
                    showTop = preferences[Keys.DANMAKU_SHOW_TOP] ?: true,
                    showBottom = preferences[Keys.DANMAKU_SHOW_BOTTOM] ?: true,
                    blockedWords = preferences[Keys.DANMAKU_BLOCKED_WORDS].toBlockedWords(),
                ),
            )
        }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = UserSettings(),
        )

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    /**
     * 色相只存 0..359。这里的折回纯粹是脏数据兜底（外面传 400 存成 40），
     * 正常路径不会触发：主题页的滑杆自己就停在 0..359，不会再送出 360。
     */
    suspend fun setAccentHue(hue: Int) {
        dataStore.edit { it[Keys.ACCENT_HUE] = ((hue % 360) + 360) % 360 }
    }

    /** 透明度只存 0..100 的百分数，越界挡在门口 */
    suspend fun setCardTransparency(percent: Int) {
        dataStore.edit { it[Keys.CARD_TRANSPARENCY] = percent.coerceIn(0, 100) }
    }

    suspend fun setBarTransparency(percent: Int) {
        dataStore.edit { it[Keys.BAR_TRANSPARENCY] = percent.coerceIn(0, 100) }
    }

    /** 实时毛玻璃的模糊半径：只存 0..MaxBlurRadius 的 dp 整数 */
    suspend fun setBlurRadius(radius: Int) {
        dataStore.edit { it[Keys.BLUR_RADIUS] = radius.coerceIn(0, MaxBlurRadius) }
    }

    suspend fun setSimulatedScrim(percent: Int) {
        dataStore.edit { it[Keys.SIMULATED_SCRIM] = percent.coerceIn(0, 100) }
    }


    suspend fun setHideCarouselTitle(hide: Boolean) {
        dataStore.edit { it[Keys.HIDE_CAROUSEL_TITLE] = hide }
    }

    suspend fun setShowTopBarControlsOnScroll(show: Boolean) {
        dataStore.edit { it[Keys.SHOW_TOP_BAR_CONTROLS_ON_SCROLL] = show }
    }

    suspend fun setPageMotion(motion: PageMotion) {
        dataStore.edit { it[Keys.PAGE_MOTION] = motion.name }
    }

    suspend fun setPreferredQuality(quality: VideoQuality) {
        dataStore.edit { it[Keys.QUALITY] = quality.name }
    }

    suspend fun setSubtitleLanguage(languageTag: String) {
        dataStore.edit { it[Keys.SUBTITLE_LANGUAGE] = languageTag }
    }

    suspend fun setWifiOnly(enabled: Boolean) {
        dataStore.edit { it[Keys.WIFI_ONLY] = enabled }
    }

    /**
     * 弹幕设置整组写入：弹幕面板与设置页每次改动都把完整 [DanmakuSettings] 交回来。
     *
     * 百分比项挡在各自合法区间，屏蔽词去首尾空白、去空词、保序去重后按行拼接；
     * 所有键在同一个事务里落盘，订阅方不会看到改到一半的中间态。
     */
    suspend fun setDanmaku(settings: DanmakuSettings) {
        val blockedWords = settings.blockedWords
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        dataStore.edit { preferences ->
            preferences[Keys.DANMAKU_ENABLED] = settings.enabled
            preferences[Keys.DANMAKU_OPACITY] =
                settings.opacity.coerceIn(MinDanmakuOpacity, MaxDanmakuOpacity)
            preferences[Keys.DANMAKU_FONT_SCALE] =
                settings.fontScale.coerceIn(MinDanmakuFontScale, MaxDanmakuFontScale)
            preferences[Keys.DANMAKU_SPEED_SCALE] =
                settings.speedScale.coerceIn(MinDanmakuSpeedScale, MaxDanmakuSpeedScale)
            preferences[Keys.DANMAKU_DISPLAY_AREA] = settings.displayArea.name
            preferences[Keys.DANMAKU_SHOW_SCROLL] = settings.showScroll
            preferences[Keys.DANMAKU_SHOW_TOP] = settings.showTop
            preferences[Keys.DANMAKU_SHOW_BOTTOM] = settings.showBottom
            preferences[Keys.DANMAKU_BLOCKED_WORDS] = blockedWords.joinToString(BLOCKED_WORD_SEPARATOR)
        }
    }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_HUE = intPreferencesKey("accent_hue")
        val CARD_TRANSPARENCY = intPreferencesKey("card_transparency")
        val BAR_TRANSPARENCY = intPreferencesKey("bar_transparency")
        val BLUR_RADIUS = intPreferencesKey("blur_radius")
        val SIMULATED_SCRIM = intPreferencesKey("simulated_scrim")
        /** 旧版键：只用于迁移，不再写入 */
        val BLUR_STRENGTH = intPreferencesKey("blur_strength")
        val HIDE_CAROUSEL_TITLE = booleanPreferencesKey("hide_carousel_title")
        val SHOW_TOP_BAR_CONTROLS_ON_SCROLL = booleanPreferencesKey("show_top_bar_controls_on_scroll")
        val PAGE_MOTION = stringPreferencesKey("page_motion")
        val QUALITY = stringPreferencesKey("preferred_quality")
        val SUBTITLE_LANGUAGE = stringPreferencesKey("subtitle_language")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val DANMAKU_ENABLED = booleanPreferencesKey("danmaku_enabled")
        val DANMAKU_OPACITY = intPreferencesKey("danmaku_opacity")
        val DANMAKU_FONT_SCALE = intPreferencesKey("danmaku_font_scale")
        val DANMAKU_SPEED_SCALE = intPreferencesKey("danmaku_speed_scale")
        val DANMAKU_DISPLAY_AREA = stringPreferencesKey("danmaku_display_area")
        val DANMAKU_SHOW_SCROLL = booleanPreferencesKey("danmaku_show_scroll")
        val DANMAKU_SHOW_TOP = booleanPreferencesKey("danmaku_show_top")
        val DANMAKU_SHOW_BOTTOM = booleanPreferencesKey("danmaku_show_bottom")
        val DANMAKU_BLOCKED_WORDS = stringPreferencesKey("danmaku_blocked_words")
    }
}

/** 屏蔽词存储分隔符：取换行，用户输入的单个屏蔽词不含换行 */
private const val BLOCKED_WORD_SEPARATOR = "\n"

private fun String?.toDanmakuDisplayArea(): DanmakuDisplayArea =
    DanmakuDisplayArea.entries.firstOrNull { it.name == this } ?: DanmakuDisplayArea.Full

private fun String?.toBlockedWords(): List<String> =
    this?.split(BLOCKED_WORD_SEPARATOR).orEmpty().map { it.trim() }.filter { it.isNotEmpty() }

private fun String?.toThemeMode(): ThemeMode =
    ThemeMode.entries.firstOrNull { it.name == this } ?: ThemeMode.System

private fun String?.toQuality(): VideoQuality =
    VideoQuality.entries.firstOrNull { it.name == this } ?: VideoQuality.Auto

private fun String?.toPageMotion(): PageMotion =
    PageMotion.entries.firstOrNull { it.name == this } ?: PageMotion.Default
