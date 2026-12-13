package com.liomix.mikomi.feature.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.liomix.mikomi.core.data.repository.AnimeRepository
import com.liomix.mikomi.core.data.repository.PlaybackRepository
import com.liomix.mikomi.core.media.PlaybackController
import com.liomix.mikomi.core.model.Anime
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class PlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val animeRepository: AnimeRepository,
    private val playbackRepository: PlaybackRepository,
    private val playbackController: PlaybackController,
) : ViewModel() {

    private val route: PlayerRoute = savedStateHandle.toRoute()

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    /** 播放器实例自 VM 创建起就稳定，UI 只负责把它挂到画面上。 */
    val player = playbackController.player

    init {
        load()
        startProgressTicker()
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

            val resumePosition = playbackRepository.progressFor(anime.id, episode.id)?.positionMs ?: 0L
            playbackController.prepare(episode, resumePosition)
            _uiState.update { it.copy(anime = anime, episode = episode, isLoading = false) }
        }
    }

    private suspend fun loadFromNetwork(): Anime? {
        animeRepository.refreshAnime(route.animeId)
        return animeRepository.observeAnime(route.animeId).first()
    }

    private fun startProgressTicker() {
        viewModelScope.launch {
            while (isActive) {
                delay(PROGRESS_INTERVAL_MS)
                persistProgress()
            }
        }
    }

    private fun persistProgress() {
        val state = _uiState.value
        val anime = state.anime ?: return
        val episode = state.episode ?: return
        val position = player.currentPosition
        if (position <= 0L) return
        val duration = player.duration.takeIf { it > 0L } ?: episode.durationMs
        viewModelScope.launch {
            playbackRepository.saveProgress(anime, episode, position, duration)
        }
    }

    fun pause() {
        if (player.isPlaying) player.pause()
    }

    override fun onCleared() {
        persistProgress()
        player.pause()
        super.onCleared()
    }

    private companion object {
        const val PROGRESS_INTERVAL_MS = 5_000L
    }
}
