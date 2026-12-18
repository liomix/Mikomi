package com.liomix.mikomi.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liomix.mikomi.core.common.onFailure
import com.liomix.mikomi.core.data.repository.AnimeRepository
import com.liomix.mikomi.core.data.repository.PlaybackRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val animeRepository: AnimeRepository,
    playbackRepository: PlaybackRepository,
) : ViewModel() {

    private val isRefreshing = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<HomeUiState> = combine(
        animeRepository.observeTrending(),
        playbackRepository.observeContinueWatching(),
        isRefreshing,
        errorMessage,
    ) { trending, continueWatching, refreshing, error ->
        HomeUiState(
            // 模拟数据：真实数据为空时先用它撑页面，接口接上后删掉这层兜底
            trending = trending.ifEmpty { sampleAnime },
            continueWatching = continueWatching,
            isRefreshing = refreshing,
            errorMessage = error,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(trending = sampleAnime, isRefreshing = true),
    )

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            isRefreshing.value = true
            animeRepository.refreshTrending().onFailure { error ->
                errorMessage.value = error.message ?: "刷新失败"
            }
            isRefreshing.value = false
        }
    }
}
