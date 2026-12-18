package com.liomix.mikomi.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liomix.mikomi.core.datastore.UserSettingsRepository
import com.liomix.mikomi.core.model.ThemeMode
import com.liomix.mikomi.core.model.UserSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class AppViewModel @Inject constructor(
    private val settingsRepository: UserSettingsRepository,
) : ViewModel() {

    /**
     * 外观相关的设置只在这一层订阅一次：主题明暗与色相都从这一份数据来，
     * 设置页改完立刻生效，不需要页面之间互相通知。
     */
    val settings: StateFlow<UserSettings> = settingsRepository.settings
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = settingsRepository.settings.value,
        )

    /**
     * 日夜切换由宿主写：切换前要先抓一帧旧画面做擦除遮罩，写入时机只能由宿主掌握，
     * 不能留在页面里自己改设置 —— 否则画面已经换了，遮罩里的「旧画面」其实是新的。
     */
    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }
}
