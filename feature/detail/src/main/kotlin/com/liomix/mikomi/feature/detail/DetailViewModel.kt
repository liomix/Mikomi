package com.liomix.mikomi.feature.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.liomix.mikomi.core.common.onFailure
import com.liomix.mikomi.core.data.repository.AnimeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class DetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val animeRepository: AnimeRepository,
) : ViewModel() {

    private val route: DetailRoute = savedStateHandle.toRoute()
    private val errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<DetailUiState> = combine(
        animeRepository.observeAnime(route.animeId),
        animeRepository.observeEpisodes(route.animeId),
        errorMessage,
    ) { anime, episodes, error ->
        DetailUiState(
            anime = anime,
            episodes = episodes,
            isLoading = false,
            errorMessage = error,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DetailUiState(),
    )

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            animeRepository.refreshAnime(route.animeId).onFailure { error ->
                errorMessage.value = error.message ?: "加载失败"
            }
        }
    }

    fun toggleFavorite() {
        val anime = uiState.value.anime ?: return
        viewModelScope.launch {
            animeRepository.setFavorite(anime.id, !anime.isFavorite)
        }
    }
}
