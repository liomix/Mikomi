package com.liomix.mikomi.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liomix.mikomi.core.common.onFailure
import com.liomix.mikomi.core.common.onSuccess
import com.liomix.mikomi.core.data.repository.HomeAniSectionRepository
import com.liomix.mikomi.core.model.Anime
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
    private val homeAniSectionRepository: HomeAniSectionRepository,
) : ViewModel() {

    private val trending = MutableStateFlow<List<Anime>>(emptyList())
    private val isRefreshing = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<HomeUiState> = combine(
        trending,
        isRefreshing,
        errorMessage,
    ) { list, refreshing, error ->
        HomeUiState(
            trending = list,
            isRefreshing = refreshing,
            errorMessage = error,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(isRefreshing = true),
    )

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            isRefreshing.value = true
            errorMessage.value = null
            homeAniSectionRepository.getHomeAnime()
                .onSuccess { list -> trending.value = list }
                .onFailure { error -> errorMessage.value = error.message ?: "加载失败" }
            isRefreshing.value = false
        }
    }
}
