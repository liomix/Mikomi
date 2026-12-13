package com.liomix.mikomi.feature.settings

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.liomix.mikomi.feature.settings.theme.ThemeScreen
import kotlinx.serialization.Serializable

@Serializable
data object SettingsRoute

/** 设置的二级页：主题。压在设置页之上，返回回到设置页。 */
@Serializable
data object ThemeRoute

fun NavGraphBuilder.settingsSection(
    onBack: () -> Unit,
    onOpenTheme: () -> Unit,
) {
    composable<SettingsRoute> {
        SettingsScreen(onBack = onBack, onOpenTheme = onOpenTheme)
    }
}

fun NavGraphBuilder.themeSection(
    onBack: () -> Unit,
) {
    composable<ThemeRoute> {
        ThemeScreen(onBack = onBack)
    }
}
