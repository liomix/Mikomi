package com.liomix.mikomi.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liomix.mikomi.core.common.onFailure
import com.liomix.mikomi.core.common.onSuccess
import com.liomix.mikomi.core.data.repository.HomeAniSectionRepository
import com.liomix.mikomi.core.data.repository.HomeCarouselRepository
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.Carousel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val homeCarouselRepository: HomeCarouselRepository,
    private val homeAniSectionRepository: HomeAniSectionRepository,
) : ViewModel() {

    private val carousel = MutableStateFlow<List<Carousel>>(emptyList())
    private val trending = MutableStateFlow<List<Anime>>(emptyList())
    private val isRefreshing = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<HomeUiState> = combine(
        carousel,
        trending,
        isRefreshing,
        errorMessage,
    ) { carouselList, trendingList, refreshing, error ->
        HomeUiState(
            carousel = carouselList,
            trending = trendingList,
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
            // 轮播与动漫区各走各的仓库并行取数：一边失败不拖累另一边已拿到的内容
            val completed = withTimeoutOrNull(LOAD_TIMEOUT_MS) {
                coroutineScope {
                    launch {
                        homeCarouselRepository.getHomeCarousel()
                            .onSuccess { list -> carousel.value = list }
                            .onFailure { error -> errorMessage.value = error.message ?: "加载失败" }
                    }
                    launch {
                        homeAniSectionRepository.getHomeAnime()
                            .onSuccess { list -> trending.value = list }
                            .onFailure { error -> errorMessage.value = error.message ?: "加载失败" }
                    }
                }
                true
            }
            // 到点还没有结果：收掉骨架屏，按空状态展示（带重试）
            if (completed == null) {
                errorMessage.value = "加载超时，请稍后重试"
            }
            isRefreshing.value = false
        }
    }

    private companion object {
        /** 加载态最长保留 30 秒，超过就转空状态，不让骨架无限转 */
        const val LOAD_TIMEOUT_MS = 30_000L
    }
}
