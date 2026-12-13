package com.liomix.mikomi.feature.settings

import com.liomix.mikomi.core.model.UserSettings

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
)
