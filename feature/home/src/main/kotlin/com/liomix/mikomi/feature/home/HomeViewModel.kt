package com.liomix.mikomi.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liomix.mikomi.core.data.repository.HomeAnimeSectionRepository
import com.liomix.mikomi.core.data.repository.HomeCarouselRepository
import com.liomix.mikomi.core.datastore.UserSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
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
    private val homeAnimeSectionRepository: HomeAnimeSectionRepository,
    private val settingsRepository: UserSettingsRepository,
) : ViewModel() {

    /** 页尾加载更多动画是否显示 */
    private val isLoadingMore = MutableStateFlow(false)

    /** 当前刷新任务（含自动首载）：重复触发只等这一趟收尾，不叠加请求 */
    private var refreshJob: Job? = null

    /** 当前加载更多任务；同一时刻只允许一趟，重复触底只等它收尾 */
    private var loadMoreJob: Job? = null

    val uiState: StateFlow<HomeUiState> = combine(
        homeCarouselRepository.observeHomeCarousel(),
        homeAnimeSectionRepository.observeHomeAnime(),
        settingsRepository.settings,
        isLoadingMore,
    ) { carouselList, homeAnime, settings, loadingMore ->
        HomeUiState(
            carousel = carouselList,
            trending = homeAnime.items,
            hideCarouselTitle = settings.hideCarouselTitle,
            showTopBarControlsOnScroll = settings.showTopBarControlsOnScroll,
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
        refreshJob = viewModelScope.launch { runRefresh(force = false) }
    }

    /**
     * 刷新（普通刷新 / 下拉刷新统一挂在 [Refresh] 组件的 onRefresh 上）：
     * 忽略缓存 TTL 强制联网，转圈与限流由组件负责。
     *
     * 如果已有一趟在跑（例如自动首载），等它收尾就返回，不叠加第二趟请求。
     */
    suspend fun refresh(force: Boolean = true) {
        val running = refreshJob?.takeIf { it.isActive }
        if (running != null) {
            running.join()
            return
        }
        val job = viewModelScope.async { runRefresh(force) }
        refreshJob = job
        job.invokeOnCompletion { if (refreshJob === job) refreshJob = null }
        job.await()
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
                homeAnimeSectionRepository.loadMoreHomeAnime()
            } finally {
                isLoadingMore.value = false
            }
        }
    }

    /** 两路仓库并行刷新，失败保留旧缓存；转圈与冷却由 [Refresh] 组件统一管 */
    private suspend fun runRefresh(force: Boolean) {
        coroutineScope {
            launch { homeCarouselRepository.refreshHomeCarousel(force) }
            launch { homeAnimeSectionRepository.refreshHomeAnime(force) }
        }
    }
}
