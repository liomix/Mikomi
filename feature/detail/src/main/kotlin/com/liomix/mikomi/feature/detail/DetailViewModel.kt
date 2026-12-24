package com.liomix.mikomi.feature.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.data.repository.DetailCreditsRepository
import com.liomix.mikomi.core.data.repository.DetailAniSummaryRepository
import com.liomix.mikomi.core.model.Anime
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 详情页状态持有者：头部摘要（[DetailAniSummaryRepository]）与角色/主创（[DetailCreditsRepository]）。
 *
 * 本地缓存是页面唯一数据源：订阅仓库的观察流立刻显示已有内容；
 * 摘要进页刷新一次；角色 & 主创在首次进入对应标签时懒加载，避免打开详情就多发两个请求。
 * 刷新失败时没有缓存才进入错误态，有旧缓存则继续展示旧值，不因一次刷新失败清空页面。
 */
@HiltViewModel
class DetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val detailAniSummaryRepository: DetailAniSummaryRepository,
    private val detailCreditsRepository: DetailCreditsRepository,
) : ViewModel() {

    private val route: DetailRoute = savedStateHandle.toRoute<DetailRoute>()
    private val animeId: String = route.animeId

    /** 从首页卡片带来的已知信息：详情数据回来前先撑住头部，封面就是飞进来的那一张 */
    private val previewAnime: Anime? = route.previewTitle?.let { title ->
        Anime(
            id = animeId,
            title = title,
            coverUrl = route.previewCoverUrl,
            bannerUrl = route.previewBannerUrl,
        )
    }

    private val isLoading = MutableStateFlow(true)
    private val errorMessage = MutableStateFlow<String?>(null)
    private var refreshJob: Job? = null

    /** 角色 & 主创的加载进度：首次进入「角色&主创」标签才从 [CreditsLoad.Idle] 出发 */
    private val creditsLoad = MutableStateFlow<CreditsLoad>(CreditsLoad.Idle)
    private var creditsJob: Job? = null

    val uiState: StateFlow<DetailUiState> = combine(
        detailAniSummaryRepository.observeSummary(animeId),
        detailCreditsRepository.observeCredits(animeId),
        creditsLoad,
        isLoading,
        errorMessage,
    ) { anime, credits, creditLoad, loading, error ->
        val shown = anime ?: previewAnime
        val creditsError = (creditLoad as? CreditsLoad.Failed)?.message?.takeIf { credits.isEmpty }
        DetailUiState(
            anime = shown,
            // 有缓存或入场已知信息时 isLoading 恒为 false：刷新失败也不遮住已经可读的头部
            isLoading = shown == null && loading,
            isFactsLoading = anime == null && loading,
            credits = credits,
            // 空内容且还没成功加载过才显示骨架；失败后交给错误态，有缓存直接展示旧值
            isCreditsLoading = credits.isEmpty &&
                creditsError == null &&
                creditLoad != CreditsLoad.Loaded,
            creditsError = creditsError,
            errorMessage = if (shown == null) error else null,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DetailUiState(
            anime = previewAnime,
            isLoading = previewAnime == null,
            isFactsLoading = previewAnime != null,
        ),
    )

    init {
        refresh()
    }

    /**
     * 进入「角色&主创」标签时触发首次加载；已经请求过（成功或失败）就不再自动重拉，
     * 失败重试由用户点重试按钮触发，避免来回切标签反复打接口。
     */
    fun loadCredits() {
        if (creditsLoad.value != CreditsLoad.Idle) return
        refreshCredits()
    }

    /** 角色 & 主创加载失败后的重试入口 */
    fun retryCredits() {
        if (creditsLoad.value is CreditsLoad.Loading) return
        refreshCredits()
    }

    private fun refreshCredits() {
        if (creditsJob?.isActive == true) return
        creditsJob = viewModelScope.launch {
            creditsLoad.value = CreditsLoad.Loading
            creditsLoad.value = when (val result = detailCreditsRepository.refreshCredits(animeId)) {
                is DataResult.Success -> CreditsLoad.Loaded
                is DataResult.Failure -> CreditsLoad.Failed(result.error.message ?: "加载失败")
            }
        }
    }

    /**
     * 拉取最新摘要：同一时刻只跑一趟；不清空旧缓存，失败错误仅在无缓存时呈现。
     * 成功时保持等待 Room 观察流送回新值，不在返回结果与数据库回写之间闪一帧空内容。
     */
    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            isLoading.value = true
            errorMessage.value = null
            when (val result = detailAniSummaryRepository.refreshSummary(animeId)) {
                is DataResult.Success -> Unit
                is DataResult.Failure -> {
                    isLoading.value = false
                    errorMessage.value = result.error.message ?: "加载失败"
                }
            }
        }
    }
}

/** 角色 & 主创的加载进度；只在 ViewModel 内部流转，对外折算成 [DetailUiState] 的三项 */
private sealed interface CreditsLoad {
    data object Idle : CreditsLoad

    data object Loading : CreditsLoad

    data object Loaded : CreditsLoad

    data class Failed(val message: String) : CreditsLoad
}
