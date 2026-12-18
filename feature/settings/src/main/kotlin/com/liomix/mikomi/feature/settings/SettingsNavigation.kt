package com.liomix.mikomi.feature.settings

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.liomix.mikomi.feature.settings.appearance.HomeCarouselSetting
import com.liomix.mikomi.feature.settings.appearance.ThemeSetting
import kotlinx.serialization.Serializable

@Serializable
data object SettingsRoute

/** 设置的二级页：主题。压在设置页之上，返回回到设置页。 */
@Serializable
data object ThemeRoute

/** 设置的二级页：轮播图。 */
@Serializable
data object HomeCarouselSettingRoute

fun NavGraphBuilder.settingsSection(
    onBack: () -> Unit,
    onOpenTheme: () -> Unit,
    onOpenHomeCarouselSetting: () -> Unit,
) {
    composable<SettingsRoute> {
        SettingsScreen(
            onBack = onBack,
            onOpenTheme = onOpenTheme,
            onOpenHomeCarouselSetting = onOpenHomeCarouselSetting,
        )
    }
}

fun NavGraphBuilder.themeSection(
    onBack: () -> Unit,
) {
    composable<ThemeRoute> {
        ThemeSetting(onBack = onBack)
    }
}

fun NavGraphBuilder.homeCarouselSettingSection(
    onBack: () -> Unit,
) {
    composable<HomeCarouselSettingRoute> {
        HomeCarouselSetting(onBack = onBack)
    }
}
