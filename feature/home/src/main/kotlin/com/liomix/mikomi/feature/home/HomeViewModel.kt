package com.liomix.mikomi.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liomix.mikomi.core.common.onSuccess
import com.liomix.mikomi.core.data.repository.HomeAniSectionRepository
import com.liomix.mikomi.core.data.repository.HomeCarouselRepository
import com.liomix.mikomi.core.datastore.UserSettingsRepository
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

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val homeCarouselRepository: HomeCarouselRepository,
    private val homeAniSectionRepository: HomeAniSectionRepository,
    private val settingsRepository: UserSettingsRepository,
) : ViewModel() {

    private val carousel = MutableStateFlow<List<Carousel>>(emptyList())
    private val trending = MutableStateFlow<List<Anime>>(emptyList())

    val uiState: StateFlow<HomeUiState> = combine(
        carousel,
        trending,
        settingsRepository.settings,
    ) { carouselList, trendingList, settings ->
        HomeUiState(
            carousel = carouselList,
            trending = trendingList,
            hideCarouselTitle = settings.hideCarouselTitle,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    init {
        refresh()
    }

    /**
     * 轮播与动漫区各走各的仓库并行取数。
     *
     * 失败时保持原列表不变（初始为空就一直显示加载态，不切空状态）；
     * 两路互不影响，一边先回来就先把那一段展示出来。
     */
    fun refresh() {
        viewModelScope.launch {
            coroutineScope {
                launch {
                    homeCarouselRepository.getHomeCarousel()
                        .onSuccess { list -> carousel.value = list }
                }
                launch {
                    homeAniSectionRepository.getHomeAnime()
                        .onSuccess { list -> trending.value = list }
                }
            }
        }
    }
}
