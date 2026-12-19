package com.liomix.mikomi.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liomix.mikomi.core.data.repository.HomeAniSectionRepository
import com.liomix.mikomi.core.data.repository.HomeCarouselRepository
import com.liomix.mikomi.core.datastore.UserSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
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

    /** 下拉刷新指示器状态：只有用户触发的那一趟为 true，自动首载不点亮 */
    private val isRefreshing = MutableStateFlow(false)

    /** 当前刷新任务；重复触发时只等这一趟收尾，不叠加请求 */
    private var refreshJob: Job? = null

    val uiState: StateFlow<HomeUiState> = combine(
        homeCarouselRepository.observeHomeCarousel(),
        homeAniSectionRepository.observeHomeAnime(),
        settingsRepository.settings,
        isRefreshing,
    ) { carouselList, trendingList, settings, refreshing ->
        HomeUiState(
            carousel = carouselList,
            trending = trendingList,
            hideCarouselTitle = settings.hideCarouselTitle,
            isRefreshing = refreshing,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    init {
        // 首次进入按 TTL 决定是否联网：缓存仍新就不发请求，也不点亮下拉指示器
        launchRefresh(force = false)
    }

    /**
     * 用户下拉刷新：忽略缓存 TTL 强制联网，并点亮下拉指示器。
     *
     * 如果已有一趟刷新在跑（例如自动首载），只把指示器挂上去等它收尾，
     * 不并发重复请求。
     */
    fun onPullRefresh() {
        isRefreshing.value = true
        if (refreshJob?.isActive == true) return
        launchRefresh(force = true)
    }

    /**
     * 两路仓库并行刷新，失败保留旧缓存；无论自动还是手动，收尾统一在 finally 清指示器。
     */
    private fun launchRefresh(force: Boolean) {
        refreshJob = viewModelScope.launch {
            try {
                coroutineScope {
                    launch { homeCarouselRepository.refreshHomeCarousel(force) }
                    launch { homeAniSectionRepository.refreshHomeAnime(force) }
                }
            } finally {
                isRefreshing.value = false
            }
        }
    }
}
