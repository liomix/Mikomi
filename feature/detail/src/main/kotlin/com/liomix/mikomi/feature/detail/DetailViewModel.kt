package com.liomix.mikomi.feature.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.data.repository.AniSummaryRepository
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
 * 详情页状态持有者：目前只负责头部摘要（[AniSummaryRepository]）。
 *
 * 本地缓存是页面唯一数据源：订阅仓库的 `observeSummary` 立刻显示已有摘要；
 * 进入页面同时发起一次远程刷新，成功由仓库回写 Room 后自然推送新值，失败时
 * 没有缓存才进入错误态，有旧缓存则继续展示旧摘要，不因一次刷新失败清空页面。
 */
@HiltViewModel
class DetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val aniSummaryRepository: AniSummaryRepository,
) : ViewModel() {

    private val animeId: String = savedStateHandle.toRoute<DetailRoute>().animeId

    private val isLoading = MutableStateFlow(true)
    private val errorMessage = MutableStateFlow<String?>(null)
    private var refreshJob: Job? = null

    val uiState: StateFlow<DetailUiState> = combine(
        aniSummaryRepository.observeSummary(animeId),
        isLoading,
        errorMessage,
    ) { anime, loading, error ->
        DetailUiState(
            anime = anime,
            // 有缓存时 isLoading 恒为 false：刷新失败也不遮住已经可读的摘要
            isLoading = anime == null && loading,
            errorMessage = if (anime == null) error else null,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DetailUiState(),
    )

    init {
        refresh()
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
            when (val result = aniSummaryRepository.refreshSummary(animeId)) {
                is DataResult.Success -> Unit
                is DataResult.Failure -> {
                    isLoading.value = false
                    errorMessage.value = result.error.message ?: "加载失败"
                }
            }
        }
    }
}
