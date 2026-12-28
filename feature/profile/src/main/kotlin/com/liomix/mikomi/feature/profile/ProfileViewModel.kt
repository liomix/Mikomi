package com.liomix.mikomi.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liomix.mikomi.core.data.repository.WatchHistoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 个人页状态持有者：订阅观看历史（本地 Room，最近观看在前），页面只读不写。
 * 收藏列表暂未接入数据源，留下空列表占位。
 */
@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val watchHistoryRepository: WatchHistoryRepository,
) : ViewModel() {

    val uiState: StateFlow<ProfileUiState> = watchHistoryRepository.history
        .map { history -> ProfileUiState(history = history) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ProfileUiState(),
        )

    /** 删除一条或多条观看记录；订阅流会自动把对应行从列表移除 */
    fun removeHistory(animeIds: Collection<String>) {
        if (animeIds.isEmpty()) return
        viewModelScope.launch { watchHistoryRepository.remove(animeIds) }
    }
}
