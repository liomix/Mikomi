package com.liomix.mikomi.feature.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.liomix.mikomi.core.componentpro.withProbes
import com.liomix.mikomi.core.data.repository.DetailOverviewRepository
import com.liomix.mikomi.core.data.repository.VideoSourceRepository
import com.liomix.mikomi.core.data.repository.VideoStreamRepository
import com.liomix.mikomi.core.media.player.PlaybackController
import com.liomix.mikomi.core.media.player.PlaybackEvent
import com.liomix.mikomi.core.model.video.SourceProbe
import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.model.video.VideoLine
import com.liomix.mikomi.core.model.video.VideoSourceException
import com.liomix.mikomi.core.model.video.VideoStreamKind
import com.liomix.mikomi.core.model.video.VideoStreamPlan
import com.liomix.mikomi.feature.player.shared.PlayerTab
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 播放页状态持有者：路由选择 + 视频源探测 + 出流 + 播放器控制。
 *
 * 详情页选好的 sourceId / lineName 有效就直接用；首页直接进入没有选择时，
 * 按番名探测全部启用源，取优先级最高的可用源与第一条线路并自动播第一集。
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    val controller: PlaybackController,
    private val detailOverviewRepository: DetailOverviewRepository,
    private val videoSourceRepository: VideoSourceRepository,
    private val videoStreamRepository: VideoStreamRepository,
) : ViewModel() {

    private val route: PlayerRoute = savedStateHandle.toRoute()
    private val animeId: String = route.animeId

    private val _uiState = MutableStateFlow(PlayerUiState(currentEpisodeNumber = route.episodeNumber))
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var probes: List<SourceProbe> = emptyList()
    private var currentSourceId: String? = route.sourceId
    private var currentLine: VideoLine? = null
    private var currentEpisodeNumber: Int = route.episodeNumber
    private var keyword: String = ""
    private var playJob: Job? = null
    private var pickerJob: Job? = null

    init {
        viewModelScope.launch {
            controller.events.collect { event ->
                if (event is PlaybackEvent.Failed) {
                    _uiState.update { it.copy(playbackError = "播放失败（${event.errorCodeName}）") }
                }
            }
        }
        viewModelScope.launch {
            var prepared = false
            detailOverviewRepository.observeAnime(animeId).collect { anime ->
                if (anime == null) return@collect
                _uiState.update { it.copy(title = anime.title) }
                if (!prepared) {
                    prepared = true
                    keyword = anime.title.ifBlank { anime.originalTitle.orEmpty() }
                    viewModelScope.launch { preparePlayback() }
                }
            }
        }
    }

    /** 探测可用源并按路由选择（无路由选择时取优先级最高的可用源） */
    private suspend fun preparePlayback() {
        if (keyword.isBlank()) {
            _uiState.update { it.copy(isEpisodesLoading = false, playbackError = "缺少番名，无法搜索视频源") }
            return
        }
        _uiState.update { it.copy(isEpisodesLoading = true, playbackError = null) }
        try {
            val result = videoSourceRepository.probe(keyword)
            probes = result
            val ready = result.filterIsInstance<SourceProbe.Ready>()
            val chosen = ready.firstOrNull { it.sourceId == route.sourceId } ?: ready.firstOrNull()
            if (chosen == null) {
                _uiState.update { it.copy(isEpisodesLoading = false, playbackError = "没有可用的视频源") }
                return
            }
            val line = chosen.lines.firstOrNull { it.name == route.lineName } ?: chosen.lines.firstOrNull()
            if (line == null) {
                _uiState.update { it.copy(isEpisodesLoading = false, playbackError = "该视频源没有线路") }
                return
            }
            applySelection(chosen, line, route.episodeNumber)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update {
                it.copy(isEpisodesLoading = false, playbackError = e.message ?: "探测视频源失败")
            }
        }
    }

    /** 应用一次「源 + 线路 + 集号」选择：刷新选集网格并按该集出流 */
    private fun applySelection(source: SourceProbe.Ready, line: VideoLine, episodeNumber: Int) {
        val items = line.episodes.mapIndexed { index, episode ->
            EpisodeItem(id = episode.url, number = index + 1, title = episode.name)
        }
        if (items.isEmpty()) {
            _uiState.update { it.copy(isEpisodesLoading = false, playbackError = "该线路没有剧集") }
            return
        }
        val targetIndex = (episodeNumber - 1).coerceIn(0, items.lastIndex)
        val target = items[targetIndex]
        currentSourceId = source.sourceId
        currentLine = line
        currentEpisodeNumber = target.number
        _uiState.update {
            it.copy(
                sourceName = source.sourceName,
                isEpisodesLoading = false,
                episodes = items,
                selectedEpisodeId = target.id,
                currentEpisodeNumber = target.number,
                playbackError = null,
            )
        }
        playEpisode(target.id, line.name)
    }

    /** 按当前源与线路出流：Native 直接播；Web 先提示（网页嗅探待接入） */
    private fun playEpisode(episodeUrl: String, lineName: String) {
        val sourceId = currentSourceId ?: return
        playJob?.cancel()
        _uiState.update { it.copy(isResolving = true) }
        playJob = viewModelScope.launch {
            try {
                val plan = videoStreamRepository.plan(sourceId, lineName, episodeUrl)
                when (plan) {
                    is VideoStreamPlan.Native -> {
                        val stream = plan.stream
                        controller.play(
                            url = stream.url,
                            mimeType = if (stream.kind == VideoStreamKind.Hls) PlaybackController.MIME_HLS else null,
                            headers = stream.headers,
                        )
                        _uiState.update { it.copy(isResolving = false, playbackError = null) }
                    }
                    is VideoStreamPlan.Web -> _uiState.update {
                        it.copy(isResolving = false, playbackError = "该源只提供网页播放，网页嗅探暂未接入")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: VideoSourceException) {
                _uiState.update { it.copy(isResolving = false, playbackError = e.reason.label()) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isResolving = false, playbackError = e.message ?: "出流失败")
                }
            }
        }
    }

    fun onTabSelect(tab: PlayerTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun onDanmakuToggle() {
        _uiState.update { it.copy(danmakuEnabled = !it.danmakuEnabled) }
    }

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

    /** 点某一集：切高亮并把这一集的地址交给出流 */
    fun onEpisodeClick(episode: EpisodeItem) {
        val line = currentLine ?: return
        val target = line.episodes.firstOrNull { it.url == episode.id } ?: return
        currentEpisodeNumber = episode.number
        _uiState.update {
            it.copy(selectedEpisodeId = episode.id, currentEpisodeNumber = episode.number)
        }
        playEpisode(target.url, line.name)
    }

    /** 点标签栏的源名胶囊：打开与详情页共用的选择抽屉 */
    fun onSourceClick() {
        _uiState.update { current ->
            current.copy(
                playbackPicker = current.playbackPicker.copy(
                    visible = true,
                    probes = probes,
                    selectedSourceId = currentSourceId,
                    selectedLineName = currentLine?.name,
                    isLoading = probes.isEmpty(),
                    errorMessage = null,
                ),
            )
        }
        if (probes.isEmpty() && keyword.isNotBlank()) {
            pickerJob?.cancel()
            pickerJob = viewModelScope.launch { probeForPicker(forceRefresh = false) }
        }
    }

    fun onPickerDismiss() {
        pickerJob?.cancel()
        _uiState.update { it.copy(playbackPicker = it.playbackPicker.copy(visible = false, isLoading = false)) }
    }

    fun onPickerSelectSource(sourceId: String) {
        _uiState.update { current ->
            val source = current.playbackPicker.probes
                .filterIsInstance<SourceProbe.Ready>()
                .firstOrNull { it.sourceId == sourceId } ?: return@update current
            current.copy(
                playbackPicker = current.playbackPicker.copy(
                    selectedSourceId = sourceId,
                    selectedLineName = source.lines.firstOrNull()?.name,
                ),
            )
        }
    }

    fun onPickerSelectLine(sourceId: String, lineName: String) {
        _uiState.update { current ->
            val source = current.playbackPicker.probes
                .filterIsInstance<SourceProbe.Ready>()
                .firstOrNull { it.sourceId == sourceId } ?: return@update current
            if (source.lines.none { it.name == lineName }) return@update current
            current.copy(
                playbackPicker = current.playbackPicker.copy(
                    selectedSourceId = sourceId,
                    selectedLineName = lineName,
                ),
            )
        }
    }

    fun onPickerRetry() {
        if (keyword.isBlank()) return
        pickerJob?.cancel()
        pickerJob = viewModelScope.launch { probeForPicker(forceRefresh = true) }
    }

    /** 换源确认：沿用当前集号，在新源 / 新线路里定位同一集再出流 */
    fun onPickerConfirm() {
        val picker = _uiState.value.playbackPicker
        val source = picker.probes
            .filterIsInstance<SourceProbe.Ready>()
            .firstOrNull { it.sourceId == picker.selectedSourceId } ?: return
        val line = source.lines.firstOrNull { it.name == picker.selectedLineName } ?: return
        _uiState.update { it.copy(playbackPicker = it.playbackPicker.copy(visible = false)) }
        applySelection(source, line, currentEpisodeNumber)
    }

    private suspend fun probeForPicker(forceRefresh: Boolean) {
        _uiState.update {
            it.copy(playbackPicker = it.playbackPicker.copy(isLoading = true, errorMessage = null))
        }
        try {
            val result = videoSourceRepository.probe(keyword, forceRefresh)
            probes = result
            _uiState.update { current ->
                current.copy(playbackPicker = current.playbackPicker.withProbes(result))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    playbackPicker = it.playbackPicker.copy(
                        isLoading = false,
                        errorMessage = e.message ?: "探测失败",
                    ),
                )
            }
        }
    }

    fun onPlaybackErrorShown() {
        _uiState.update { it.copy(playbackError = null) }
    }

    override fun onCleared() {
        controller.pause()
    }
}

private fun VideoFailureReason.label(): String = when (this) {
    VideoFailureReason.RuleBroken -> "规则损坏"
    VideoFailureReason.UnsupportedEngine -> "不支持的引擎"
    VideoFailureReason.SourceNotFound -> "视频源不存在"
    VideoFailureReason.NetworkError -> "网络不可用"
    VideoFailureReason.HttpError -> "站点响应异常"
    VideoFailureReason.NoResults -> "未搜索到该番"
    VideoFailureReason.NoEpisodes -> "没找到剧集"
    VideoFailureReason.NoStream -> "没找到播放地址"
    VideoFailureReason.StreamUnreachable -> "播放地址无法访问"
}
