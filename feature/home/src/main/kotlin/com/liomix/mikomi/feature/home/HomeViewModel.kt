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

    /** 页尾加载更多动画是否显示 */
    private val isLoadingMore = MutableStateFlow(false)

    /** 当前刷新任务；重复触发时只等这一趟收尾，不叠加请求 */
    private var refreshJob: Job? = null

    /** 当前加载更多任务；同一时刻只允许一趟，重复触底只等它收尾 */
    private var loadMoreJob: Job? = null

    val uiState: StateFlow<HomeUiState> = combine(
        homeCarouselRepository.observeHomeCarousel(),
        homeAniSectionRepository.observeHomeAnime(),
        settingsRepository.settings,
        isRefreshing,
        isLoadingMore,
    ) { carouselList, homeAnime, settings, refreshing, loadingMore ->
        HomeUiState(
            carousel = carouselList,
            trending = homeAnime.items,
            hideCarouselTitle = settings.hideCarouselTitle,
            showTopBarControlsOnScroll = settings.showTopBarControlsOnScroll,
            isRefreshing = refreshing,
            endReached = homeAnime.endReached,
            isLoadingMore = loadingMore,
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
     * 滚动接近末尾时预取下一页。
     *
     * 正在刷新或已有一趟加载更多时直接忽略，避免叠加请求；末页与空列表判断由仓库收口，
     * 这里只在真正发起时点亮页尾动画。
     */
    fun loadMore() {
        if (loadMoreJob?.isActive == true || refreshJob?.isActive == true) return
        loadMoreJob = viewModelScope.launch {
            isLoadingMore.value = true
            try {
                homeAniSectionRepository.loadMoreHomeAnime()
            } finally {
                isLoadingMore.value = false
            }
        }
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
