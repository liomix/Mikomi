package com.liomix.mikomi.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liomix.mikomi.core.data.repository.ProfileCollectRepository
import com.liomix.mikomi.core.data.repository.ProfileWatchHistoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 个人页状态持有者：合并订阅观看历史与收藏（都来自本地 Room，顺序由仓库保证），页面只读不写。
 */
@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val profileWatchHistoryRepository: ProfileWatchHistoryRepository,
    private val profileCollectRepository: ProfileCollectRepository,
) : ViewModel() {

    val uiState: StateFlow<ProfileUiState> =
        combine(profileWatchHistoryRepository.history, profileCollectRepository.collections) { history, collections ->
            ProfileUiState(collections = collections, history = history)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ProfileUiState(),
        )

    /** 删除一条或多条观看记录；订阅流会自动把对应行从列表移除 */
    fun removeHistory(animeIds: Collection<String>) {
        if (animeIds.isEmpty()) return
        viewModelScope.launch { profileWatchHistoryRepository.remove(animeIds) }
    }

    /** 批量取消收藏（保留番剧缓存行）；订阅流会自动把对应项从收藏网格移除 */
    fun removeCollected(animeIds: Collection<String>) {
        if (animeIds.isEmpty()) return
        viewModelScope.launch { profileCollectRepository.remove(animeIds) }
    }
}
