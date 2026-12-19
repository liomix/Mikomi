package com.liomix.mikomi.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liomix.mikomi.core.data.repository.HomeAniSectionRepository
import com.liomix.mikomi.core.data.repository.HomeCarouselRepository
import com.liomix.mikomi.core.datastore.UserSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.coroutineScope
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

    val uiState: StateFlow<HomeUiState> = combine(
        homeCarouselRepository.observeHomeCarousel(),
        homeAniSectionRepository.observeHomeAnime(),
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
     * 页面只负责触发一次刷新：内容来自本地缓存 Flow，缓存新鲜时仓库直接跳过网络。
     *
     * 两路仓库并行、互不影响；失败保持旧缓存，页面继续展示缓存内容。
     *
     * @param force true 时忽略缓存 TTL 强制联网（留给手动刷新）
     */
    fun refresh(force: Boolean = false) {
        viewModelScope.launch {
            coroutineScope {
                launch { homeCarouselRepository.refreshHomeCarousel(force) }
                launch { homeAniSectionRepository.refreshHomeAnime(force) }
            }
        }
    }
}
