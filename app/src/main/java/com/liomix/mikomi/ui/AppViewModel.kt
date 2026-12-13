package com.liomix.mikomi.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liomix.mikomi.core.datastore.UserSettingsRepository
import com.liomix.mikomi.core.model.UserSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class AppViewModel @Inject constructor(
    settingsRepository: UserSettingsRepository,
) : ViewModel() {

    /**
     * 外观相关的设置只在这一层订阅一次：主题明暗与色相都从这一份数据来，
     * 设置页改完立刻生效，不需要页面之间互相通知。
     */
    val settings: StateFlow<UserSettings> = settingsRepository.settings
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserSettings(),
        )
}
