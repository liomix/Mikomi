package com.liomix.mikomi.feature.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.liomix.mikomi.core.data.repository.AnimeRepository
import com.liomix.mikomi.core.model.Anime
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 播放页的状态持有者。视频层（`core:media/video`）暂未实现，这里只负责把这一话的
 * 番剧与剧集信息读出来；接上播放器后再在这里接 ExoPlayer 的绑定与进度回写。
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val animeRepository: AnimeRepository,
) : ViewModel() {

    private val route: PlayerRoute = savedStateHandle.toRoute()

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val anime = animeRepository.observeAnime(route.animeId).first() ?: loadFromNetwork()
            val episode = animeRepository.observeEpisodes(route.animeId).first()
                .firstOrNull { it.id == route.episodeId }

            if (anime == null || episode == null) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "这一话可能已经下架了") }
                return@launch
            }

            _uiState.update { it.copy(anime = anime, episode = episode, isLoading = false) }
        }
    }

    private suspend fun loadFromNetwork(): Anime? {
        animeRepository.refreshAnime(route.animeId)
        return animeRepository.observeAnime(route.animeId).first()
    }
}
