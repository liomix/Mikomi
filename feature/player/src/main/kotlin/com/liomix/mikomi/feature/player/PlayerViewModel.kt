package com.liomix.mikomi.feature.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.liomix.mikomi.core.componentpro.withProbes
import com.liomix.mikomi.core.data.repository.DetailOverviewRepository
import com.liomix.mikomi.core.data.repository.VideoEpisodeTitleRepository
import com.liomix.mikomi.core.data.repository.SniffSession
import com.liomix.mikomi.core.data.repository.SniffStart
import com.liomix.mikomi.core.data.repository.VideoSourceRepository
import com.liomix.mikomi.core.data.repository.VideoStreamRepository
import com.liomix.mikomi.core.data.repository.ProfileWatchHistoryRepository
import com.liomix.mikomi.core.media.player.PlaybackController
import com.liomix.mikomi.core.media.player.PlaybackEvent
import com.liomix.mikomi.core.model.WatchHistory
import com.liomix.mikomi.core.model.video.SourceProbe
import com.liomix.mikomi.core.model.video.StreamCandidate
import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.model.video.VideoLine
import com.liomix.mikomi.core.model.video.VideoSourceException
import com.liomix.mikomi.core.model.video.VideoStream
import com.liomix.mikomi.core.model.video.VideoStreamKind
import com.liomix.mikomi.core.model.video.VideoStreamPlan
import com.liomix.mikomi.feature.player.shared.PlayerTab
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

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
    private val videoEpisodeTitleRepository: VideoEpisodeTitleRepository,
    private val videoSourceRepository: VideoSourceRepository,
    private val videoStreamRepository: VideoStreamRepository,
    private val profileWatchHistoryRepository: ProfileWatchHistoryRepository,
) : ViewModel() {

    private val route: PlayerRoute = savedStateHandle.toRoute()
    private val animeId: String = route.animeId

    private val _uiState = MutableStateFlow(PlayerUiState(currentEpisodeNumber = route.episodeNumber))
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var probes: List<SourceProbe> = emptyList()
    private var currentSourceId: String? = route.sourceId
    private var currentLine: VideoLine? = null
    private var currentEpisodeNumber: Int = route.episodeNumber
    private var currentEpisodeId: String = route.episodeId
    private var currentEpisodeTitle: String? = null
    /** Bangumi 本篇小标题（集号 → 标题）；播放源集名多为纯数字，展示标题优先用它 */
    private var bangumiEpisodeTitles: Map<Int, String> = emptyMap()
    private var currentAnimeTitle: String = ""
    private var currentAnimeCoverUrl: String? = null
    private var lastHistorySavedAtMs: Long = 0L
    private var lastObservedPositionMs: Long = 0L
    private var lastObservedPlaying: Boolean = false

    /**
     * 观看历史写入专用作用域：单并发串行落库（保证先发起的旧进度不会被后发起的覆盖顺序打乱），
     * 且不随 viewModelScope 一起取消 —— 退出播放页时最后一笔强制回写仍要落盘。
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val historyWriteScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private var keyword: String = ""
    private var playJob: Job? = null
    private var pickerJob: Job? = null
    private var sniffSession: SniffSession? = null
    private var sniffTimeoutJob: Job? = null
    private var firstFrameJob: Job? = null
    private var pendingStartPositionMs: Long = route.startPositionMs.coerceAtLeast(0L)

    init {
        viewModelScope.launch {
            controller.events.collect { event ->
                when (event) {
                    PlaybackEvent.FirstFrameRendered -> {
                        if (_uiState.value.phase is PlayerPhase.Starting) {
                            _uiState.update { it.copy(phase = PlayerPhase.Playing) }
                        }
                    }
                    is PlaybackEvent.Failed -> {
                        _uiState.update {
                            it.copy(phase = PlayerPhase.Idle, playbackError = "播放失败（${event.errorCodeName}）")
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            // 观看历史分两路回写：
            // - 平时按 HISTORY_SAVE_INTERVAL_MILLIS 节流，进度轮询（200ms）很密，不能每次都落库；
            // - 暂停、拖动进度（位置跳变）立刻强制写一次，不等节流；
            // 同一部番剧一条记录，主键覆盖为最近观看的那一集。
            controller.state.collect { state ->
                val position = state.positionMs
                val paused = lastObservedPlaying && !state.isPlaying
                val jumped = abs(position - lastObservedPositionMs) >= SEEK_JUMP_THRESHOLD_MS
                lastObservedPlaying = state.isPlaying
                lastObservedPositionMs = position
                val now = System.currentTimeMillis()
                val periodicDue = now - lastHistorySavedAtMs >= HISTORY_SAVE_INTERVAL_MILLIS
                if (position > 0L && (periodicDue || paused || jumped)) {
                    persistWatchHistory(position, state.durationMs, now)
                }
            }
        }
        viewModelScope.launch {
            videoEpisodeTitleRepository.observeTitles(animeId).collect { titles ->
                bangumiEpisodeTitles = titles
                applyEpisodeTitles()
            }
        }
        viewModelScope.launch {
            // 小标题是附加信息：静默刷新，失败保留旧缓存，不阻断播放
            videoEpisodeTitleRepository.refreshTitles(animeId)
        }
        viewModelScope.launch {
            var prepared = false
            detailOverviewRepository.observeAnime(animeId).collect { anime ->
                if (anime == null) return@collect
                currentAnimeTitle = anime.title
                currentAnimeCoverUrl = anime.coverUrl
                _uiState.update { it.copy(animeTitle = anime.title) }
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
            // 优先按源 id 定位；旧观看历史没有 sourceId 时按源名兜底，再退回优先级最高的可用源
            val chosen = ready.firstOrNull { it.sourceId == route.sourceId }
                ?: ready.firstOrNull { it.sourceName == route.sourceName }
                ?: ready.firstOrNull()
            if (chosen == null) {
                _uiState.update { it.copy(isEpisodesLoading = false, playbackError = "没有可用的视频源") }
                return
            }
            // 优先按线路名定位；旧历史没有线路名时按记录里的集地址反查所属线路，最后退回第一条线路
            val line = chosen.lines.firstOrNull { it.name == route.lineName }
                ?: chosen.lines.firstOrNull { candidate -> candidate.episodes.any { it.url == route.episodeId } }
                ?: chosen.lines.firstOrNull()
            if (line == null) {
                _uiState.update { it.copy(isEpisodesLoading = false, playbackError = "该视频源没有线路") }
                return
            }
            // 以记录里的集地址为准定位集号（线路里顺序变化也能回到同一集）；找不到再用集号
            val episodeNumber = line.episodes.indexOfFirst { it.url == route.episodeId }
                .takeIf { it >= 0 }
                ?.plus(1)
                ?: route.episodeNumber
            applySelection(chosen, line, episodeNumber, startPositionMs = route.startPositionMs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update {
                it.copy(isEpisodesLoading = false, playbackError = e.message ?: "探测视频源失败")
            }
        }
    }

    /** 应用一次「源 + 线路 + 集号」选择：刷新选集网格并按该集出流 */
    private fun applySelection(
        source: SourceProbe.Ready,
        line: VideoLine,
        episodeNumber: Int,
        startPositionMs: Long = 0L,
    ) {
        val items = buildEpisodeItems(line)
        if (items.isEmpty()) {
            _uiState.update { it.copy(isEpisodesLoading = false, playbackError = "该线路没有剧集") }
            return
        }
        // 换源 / 换线路前先把旧源旧线路下的当前进度落盘
        flushWatchHistory()
        val targetIndex = (episodeNumber - 1).coerceIn(0, items.lastIndex)
        val target = items[targetIndex]
        currentSourceId = source.sourceId
        currentLine = line
        currentEpisodeNumber = target.number
        currentEpisodeId = target.id
        currentEpisodeTitle = target.title
        pendingStartPositionMs = startPositionMs
        _uiState.update {
            it.copy(
                sourceName = source.sourceName,
                lineName = line.name,
                isEpisodesLoading = false,
                episodes = items,
                selectedEpisodeId = target.id,
                currentEpisodeNumber = target.number,
                playbackError = null,
            )
        }
        playEpisode(target.id, line.name)
    }

    /** 按当前源与线路出流：Native 直接播；Web 开隐藏 WebView 嗅探 */
    private fun playEpisode(episodeUrl: String, lineName: String) {
        val sourceId = currentSourceId ?: return
        playJob?.cancel()
        clearSniff()
        // 新的一轮出流开始就停掉旧声音：解析遮罩是不透明黑底，底下不能再有旧视频在播
        controller.pause()
        _uiState.update { it.copy(isResolving = true, phase = PlayerPhase.Idle) }
        val startMs = pendingStartPositionMs
        playJob = viewModelScope.launch {
            try {
                when (val plan = videoStreamRepository.plan(sourceId, lineName, episodeUrl)) {
                    is VideoStreamPlan.Native -> {
                        startNative(plan.stream, startMs)
                        _uiState.update {
                            it.copy(isResolving = false, playbackError = null, phase = PlayerPhase.Playing)
                        }
                    }
                    is VideoStreamPlan.Web ->
                        beginSniff(sourceId, lineName, episodeUrl, plan)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: VideoSourceException) {
                _uiState.update {
                    it.copy(isResolving = false, phase = PlayerPhase.Idle, playbackError = e.reason.label())
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isResolving = false, phase = PlayerPhase.Idle, playbackError = e.message ?: "出流失败")
                }
            }
        }
    }

    private fun startNative(stream: VideoStream, startPositionMs: Long) {
        controller.play(
            url = stream.url,
            mimeType = if (stream.kind == VideoStreamKind.Hls) PlaybackController.MIME_HLS else null,
            headers = stream.headers,
            startPositionMs = startPositionMs,
        )
    }

    /** Web 计划：插件源开嗅探会话挂隐藏 WebView；API 源给的页面只能显式网页（暂未实现） */
    private suspend fun beginSniff(
        sourceId: String,
        lineName: String,
        episodeUrl: String,
        web: VideoStreamPlan.Web,
    ) {
        when (val start = videoStreamRepository.beginSniff(sourceId, lineName, episodeUrl, web)) {
            is SniffStart.Active -> {
                sniffSession = start.session
                _uiState.update {
                    it.copy(
                        isResolving = false,
                        playbackError = null,
                        phase = PlayerPhase.Resolving(web.pageUrl, web.userAgent),
                    )
                }
                sniffTimeoutJob?.cancel()
                sniffTimeoutJob = viewModelScope.launch {
                    delay(SNIFF_TIMEOUT_MILLIS)
                    if (_uiState.value.phase is PlayerPhase.Resolving) {
                        sniffSession = null
                        _uiState.update {
                            it.copy(phase = PlayerPhase.Idle, playbackError = "解析播放地址超时")
                        }
                    }
                }
            }
            is SniffStart.WebPage -> _uiState.update {
                it.copy(isResolving = false, playbackError = "该源只支持网页播放（暂未实现）")
            }
        }
    }

    /** 隐藏 WebView 的网络层预筛：明显不是视频的请求不往上报 */
    fun isNetworkCandidate(url: String, headers: Map<String, String>): Boolean =
        sniffSession?.mayBeStream(url, headers) ?: false

    /** WebView 嗅探上报一条原始候选；通过校验后把流交给 Media3，等首帧再撤遮罩 */
    fun onWebCandidate(pageKey: String, candidate: StreamCandidate) {
        val session = sniffSession ?: return
        val phase = _uiState.value.phase as? PlayerPhase.Resolving ?: return
        if (pageKey != phase.pageUrl) return
        viewModelScope.launch {
            val stream = session.onCandidate(pageKey, candidate) ?: return@launch
            if (_uiState.value.phase !is PlayerPhase.Resolving) return@launch
            sniffTimeoutJob?.cancel()
            sniffSession = null
            _uiState.update { it.copy(phase = PlayerPhase.Starting, playbackError = null) }
            startNative(stream, pendingStartPositionMs)
            firstFrameJob?.cancel()
            firstFrameJob = viewModelScope.launch {
                delay(FIRST_FRAME_TIMEOUT_MILLIS)
                if (_uiState.value.phase is PlayerPhase.Starting) {
                    _uiState.update { it.copy(phase = PlayerPhase.Playing) }
                }
            }
        }
    }

    private fun clearSniff() {
        sniffTimeoutJob?.cancel()
        firstFrameJob?.cancel()
        sniffSession = null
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
        playEpisodeAt(episode.number)
    }

    /** 全屏「上一集」：首集时不在范围里，直接忽略 */
    fun onPreviousEpisode() {
        playEpisodeAt(currentEpisodeNumber - 1)
    }

    /** 全屏「下一集」：末集时不在范围里，直接忽略 */
    fun onNextEpisode() {
        playEpisodeAt(currentEpisodeNumber + 1)
    }

    /** 切到指定集号并出流：集号越界忽略，切集从 0 重新开始（不继承上一集的续播位置） */
    private fun playEpisodeAt(episodeNumber: Int) {
        val line = currentLine ?: return
        val target = line.episodes.getOrNull(episodeNumber - 1) ?: return
        // 切集前把上一集的进度落盘（此时字段还是上一集的）
        flushWatchHistory()
        currentEpisodeNumber = episodeNumber
        currentEpisodeId = target.url
        currentEpisodeTitle = resolveEpisodeTitle(episodeNumber, target.title)
        pendingStartPositionMs = 0L
        _uiState.update {
            it.copy(selectedEpisodeId = target.url, currentEpisodeNumber = episodeNumber)
        }
        playEpisode(target.url, line.name)
    }

    /**
     * 剧集小标题刷新（Bangumi 小标题到达 / 缓存变化）后，把当前线路的选集标题与当前集小标题同步过去；
     * 当前集小标题变了就立刻回写历史，不等下一次进度节流。
     */
    private fun applyEpisodeTitles() {
        val line = currentLine ?: return
        val items = buildEpisodeItems(line)
        val title = items.firstOrNull { it.id == currentEpisodeId }?.title
        val changed = title != currentEpisodeTitle
        currentEpisodeTitle = title
        _uiState.update { it.copy(episodes = items) }
        if (changed) flushWatchHistory()
    }

    private fun buildEpisodeItems(line: VideoLine): List<EpisodeItem> =
        line.episodes.mapIndexed { index, episode ->
            val number = index + 1
            EpisodeItem(
                id = episode.url,
                number = number,
                title = resolveEpisodeTitle(number, episode.title),
            )
        }

    /** 小标题优先级：Bangumi 对应集号的小标题 → 站点集名（纯数字 / 仅集号会被过滤掉） */
    private fun resolveEpisodeTitle(number: Int, sourceTitle: String?): String? =
        cleanEpisodeTitle(bangumiEpisodeTitles[number]) ?: cleanEpisodeTitle(sourceTitle)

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

    /** 播放选择抽屉的刷新动作（挂起）：等这次探测真正结束才返回，刷新组件据此停转圈并进入冷却 */
    suspend fun onPickerRefresh() {
        if (keyword.isBlank()) return
        pickerJob?.cancel()
        val job = viewModelScope.launch { probeForPicker(forceRefresh = true) }
        pickerJob = job
        job.join()
    }

    /** 换源确认：沿用当前集号，在新源 / 新线路里定位同一集再出流 */
    fun onPickerConfirm() {
        val picker = _uiState.value.playbackPicker
        val source = picker.probes
            .filterIsInstance<SourceProbe.Ready>()
            .firstOrNull { it.sourceId == picker.selectedSourceId } ?: return
        val line = source.lines.firstOrNull { it.name == picker.selectedLineName } ?: return
        val resumePosition = controller.state.value.positionMs.takeIf { it > 0L } ?: 0L
        _uiState.update { it.copy(playbackPicker = it.playbackPicker.copy(visible = false)) }
        applySelection(source, line, currentEpisodeNumber, startPositionMs = resumePosition)
    }

    private suspend fun probeForPicker(forceRefresh: Boolean) {
        _uiState.update {
            it.copy(playbackPicker = it.playbackPicker.copy(isLoading = true, errorMessage = null))
        }
        try {
            // 渐进式：每测完一个源就更新一次，先回来的源先可点；全部测完才收起加载态
            videoSourceRepository.probeProgress(keyword, forceRefresh).collect { result ->
                probes = result
                _uiState.update { current ->
                    current.copy(playbackPicker = current.playbackPicker.withProbes(result, loading = true))
                }
            }
            _uiState.update { current ->
                current.copy(playbackPicker = current.playbackPicker.copy(isLoading = false))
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

    /**
     * 立即把当前播放位置写回观看历史，不等周期节流。
     *
     * 触发点：暂停、退到后台、离开 / 销毁播放页、切集、换源、拖动进度；
     * 平时仍由 [HISTORY_SAVE_INTERVAL_MILLIS] 周期兜底。
     */
    fun flushWatchHistory() {
        val state = controller.state.value
        persistWatchHistory(state.positionMs, state.durationMs, System.currentTimeMillis())
    }

    /** 快照当前番剧 / 集 / 源信息并排队串行落库；无进度或番名未知时不写 */
    private fun persistWatchHistory(positionMs: Long, durationMs: Long, updatedAtEpochMs: Long) {
        if (positionMs <= 0L || currentAnimeTitle.isBlank()) return
        lastHistorySavedAtMs = updatedAtEpochMs
        val entry = WatchHistory(
            animeId = animeId,
            episodeId = currentEpisodeId,
            animeTitle = currentAnimeTitle,
            episodeNumber = currentEpisodeNumber,
            episodeTitle = currentEpisodeTitle.orEmpty(),
            coverUrl = currentAnimeCoverUrl,
            sourceId = currentSourceId.orEmpty(),
            sourceName = _uiState.value.sourceName,
            lineName = _uiState.value.lineName,
            positionMs = positionMs,
            durationMs = durationMs,
            updatedAtEpochMs = updatedAtEpochMs,
        )
        historyWriteScope.launch { profileWatchHistoryRepository.record(entry) }
    }

    override fun onCleared() {
        flushWatchHistory()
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

private const val SNIFF_TIMEOUT_MILLIS = 12_000L
private const val FIRST_FRAME_TIMEOUT_MILLIS = 3_000L

/** 观看进度周期落库间隔：平时按 5 秒节流，关键节点另有强制写入 */
private const val HISTORY_SAVE_INTERVAL_MILLIS = 5_000L

/** 位置跳变阈值：一次进度轮询间隔 200ms，前后差值超过 2 秒视为拖动 seek，立即回写 */
private const val SEEK_JUMP_THRESHOLD_MS = 2_000L

/** 「第 x 集 / 话」整串：x 可阿拉伯数字（含全角）或中文数字，前后允许空白，结尾必须是集号单位 */
private val EpisodeNumberTitle = Regex("^第\\s*[0-9０-９零一二三四五六七八九十百千万两〇]+\\s*[集话話]$")

/**
 * 剧集小标题过滤：播放源给的集名常是纯数字（如 `08`），Bangumi 也可能出现就是集号复述的标题；
 * 纯数字或整串就是「第 x 集 / 话」（如 `第1集`、`第十二集`）时视为没有小标题。
 *
 * 返回 null 时卡片只显示集号、全屏顶栏只显示「第 N 集」。
 */
private fun cleanEpisodeTitle(raw: String?): String? {
    val title = raw?.trim().orEmpty()
    if (title.isEmpty()) return null
    if (title.all { it.isDigit() }) return null
    if (EpisodeNumberTitle.matches(title)) return null
    return title
}
