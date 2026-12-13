package com.liomix.mikomi.feature.settings.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.feature.settings.SettingsViewModel

/**
 * 主题页复用 SettingsViewModel：同一个 settings 仓库、同一个 Setter，
 * 再建一个 ThemeViewModel 只会让「谁负责写设置」变成两个入口。
 */
@Composable
fun ThemeScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    ThemeContent(
        hue = state.settings.accentHue,
        themeMode = state.settings.themeMode,
        cardTransparency = state.settings.cardTransparency,
        barTransparency = state.settings.barTransparency,
        onHueChange = viewModel::setAccentHue,
        onThemeModeChange = viewModel::setThemeMode,
        onCardTransparencyChange = viewModel::setCardTransparency,
        onBarTransparencyChange = viewModel::setBarTransparency,
        onBack = onBack,
        modifier = modifier,
    )
}
