package com.liomix.mikomi.feature.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.liomix.mikomi.core.data.repository.DetailOverviewRepository
import com.liomix.mikomi.core.media.player.PlaybackController
import com.liomix.mikomi.feature.player.shared.PlayerTab
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 播放页状态持有者：版面状态（标题、标签、弹幕开关、当前源）与播放器控制器。
 *
 * 视频源 / 出流还没接入，本版只负责「页面能立起来看」：
 * 标题跟着 [DetailOverviewRepository.observeAnime] 走（详情页刚看过的话本地就有缓存）。
 * 播放器控制器由 Hilt 提供全应用唯一实例，页面不接触 ExoPlayer。
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    val controller: PlaybackController,
    detailOverviewRepository: DetailOverviewRepository,
) : ViewModel() {

    private val animeId: String = savedStateHandle.toRoute<PlayerRoute>().animeId

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            detailOverviewRepository.observeAnime(animeId).collect { anime ->
                _uiState.update { it.copy(title = anime?.title.orEmpty()) }
            }
        }
    }

    fun onTabSelect(tab: PlayerTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun onDanmakuToggle() {
        _uiState.update { it.copy(danmakuEnabled = !it.danmakuEnabled) }
    }

    /** 选集排序切换：只翻方向，排序规则归选集网格组件 */
    fun onOrderToggle() {
        _uiState.update {
            it.copy(
                order = when (it.order) {
                    EpisodeOrder.Ascending -> EpisodeOrder.Descending
                    EpisodeOrder.Descending -> EpisodeOrder.Ascending
                },
            )
        }
    }

    /**
     * 点某一集：先把选中态切过去（高亮立即反馈）。
     * 真实的切集 / 出流等视频源层接入后在这里继续。
     */
    fun onEpisodeClick(episode: EpisodeItem) {
        _uiState.update { it.copy(selectedEpisodeId = episode.id) }
    }
}
