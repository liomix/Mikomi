package com.liomix.mikomi.feature.settings

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.liomix.mikomi.feature.settings.appearance.HomeDisplaySetting
import com.liomix.mikomi.feature.settings.appearance.ThemeSetting
import kotlinx.serialization.Serializable

@Serializable
data object SettingsRoute

/** 设置的二级页：主题。压在设置页之上，返回回到设置页。 */
@Serializable
data object ThemeRoute

/** 设置的二级页：首页显示（顶栏、轮播图）。 */
@Serializable
data object HomeDisplaySettingRoute

fun NavGraphBuilder.settingsSection(
    onBack: () -> Unit,
    onOpenTheme: () -> Unit,
    onOpenHomeDisplaySetting: () -> Unit,
) {
    composable<SettingsRoute> {
        SettingsScreen(
            onBack = onBack,
            onOpenTheme = onOpenTheme,
            onOpenHomeDisplaySetting = onOpenHomeDisplaySetting,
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

fun NavGraphBuilder.homeDisplaySettingSection(
    onBack: () -> Unit,
) {
    composable<HomeDisplaySettingRoute> {
        HomeDisplaySetting(onBack = onBack)
    }
}
