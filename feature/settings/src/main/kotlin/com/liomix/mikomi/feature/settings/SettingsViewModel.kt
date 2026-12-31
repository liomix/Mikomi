package com.liomix.mikomi.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liomix.mikomi.core.datastore.UserSettingsRepository
import com.liomix.mikomi.core.model.DanmakuSettings
import com.liomix.mikomi.core.model.PageMotion
import com.liomix.mikomi.core.model.ThemeMode
import com.liomix.mikomi.core.model.VideoQuality
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: UserSettingsRepository,
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = settingsRepository.settings
        .map { SettingsUiState(settings = it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            // 用仓库已经加载好的当前值作初值：避免进页先显示默认值再跳回真实设置
            initialValue = SettingsUiState(settings = settingsRepository.settings.value),
        )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    /** 拖动色相滑杆时会被高频调用，直接落盘：DataStore 自己会合并连续写入 */
    fun setAccentHue(hue: Int) {
        viewModelScope.launch { settingsRepository.setAccentHue(hue) }
    }

    fun setCardTransparency(percent: Int) {
        viewModelScope.launch { settingsRepository.setCardTransparency(percent) }
    }

    fun setBarTransparency(percent: Int) {
        viewModelScope.launch { settingsRepository.setBarTransparency(percent) }
    }

    fun setBlurRadius(radius: Int) {
        viewModelScope.launch { settingsRepository.setBlurRadius(radius) }
    }

    fun setSimulatedScrim(percent: Int) {
        viewModelScope.launch { settingsRepository.setSimulatedScrim(percent) }
    }


    fun setHideCarouselTitle(hide: Boolean) {
        viewModelScope.launch { settingsRepository.setHideCarouselTitle(hide) }
    }

    fun setShowTopBarControlsOnScroll(show: Boolean) {
        viewModelScope.launch { settingsRepository.setShowTopBarControlsOnScroll(show) }
    }

    fun setPageMotion(motion: PageMotion) {
        viewModelScope.launch { settingsRepository.setPageMotion(motion) }
    }

    fun setQuality(quality: VideoQuality) {
        viewModelScope.launch { settingsRepository.setPreferredQuality(quality) }
    }

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setWifiOnly(enabled) }
    }

    /** 弹幕设置整组落盘：弹幕面板每次提交完整对象，仓库统一做区间夹取与屏蔽词整理 */
    fun setDanmaku(settings: DanmakuSettings) {
        viewModelScope.launch { settingsRepository.setDanmaku(settings) }
    }
}
