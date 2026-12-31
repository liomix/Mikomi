package com.liomix.mikomi.feature.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.liomix.mikomi.core.componentpro.withProbes
import com.liomix.mikomi.core.danmaku.timeline.DanmakuTimeline
import com.liomix.mikomi.core.data.repository.DanmakuRepository
import com.liomix.mikomi.core.data.repository.DanmakuStatus
import com.liomix.mikomi.core.data.repository.DetailOverviewRepository
import com.liomix.mikomi.core.data.repository.ProfileWatchHistoryRepository
import com.liomix.mikomi.core.data.repository.SniffSession
import com.liomix.mikomi.core.data.repository.SniffStart
import com.liomix.mikomi.core.data.repository.VideoEpisodeTitleRepository
import com.liomix.mikomi.core.data.repository.VideoSourceRepository
import com.liomix.mikomi.core.data.repository.VideoStreamRepository
import com.liomix.mikomi.core.datastore.UserSettingsRepository
import com.liomix.mikomi.core.media.player.PlaybackController
import com.liomix.mikomi.core.media.player.PlaybackEvent
import com.liomix.mikomi.core.model.DanmakuSettings
import com.liomix.mikomi.core.model.WatchHistory
import com.liomix.mikomi.core.model.searchKeyword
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 播放页状态持有者：路由选择 + 视频源探测 + 出流 + 播放器控制。
 *
 * 详情页选好的 sourceId / lineName 有效就直接用；首页直接进入没有选择时，
 * 按番名探测全部启用源，取优先级最高的可用源与第一条线路并自动播第一集。
 *
 * 状态分三层，互不混用：
 * - [session]：当前「源 + 线路 + 集」不可变快照，历史回写与切集都只读它；
 * - [_uiState]：版面需要的事实（标题、选集、阶段、抽屉）；
 * - [historyRecorder]：观看历史的节流与落库。
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    val controller: PlaybackController,
    private val detailOverviewRepository: DetailOverviewRepository,
    private val videoEpisodeTitleRepository: VideoEpisodeTitleRepository,
    private val videoSourceRepository: VideoSourceRepository,
    private val videoStreamRepository: VideoStreamRepository,
    private val danmakuRepository: DanmakuRepository,
    private val userSettingsRepository: UserSettingsRepository,
    profileWatchHistoryRepository: ProfileWatchHistoryRepository,
) : ViewModel() {

    private val route: PlayerRoute = savedStateHandle.toRoute()
    private val animeId: String = route.animeId

    private val _uiState = MutableStateFlow(
        PlayerUiState(
            currentEpisodeNumber = route.episodeNumber,
            phase = PlayerPhase.Searching,
        ),
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val historyRecorder = PlaybackHistoryRecorder(profileWatchHistoryRepository)

    private var keyword: String = ""
    private var animeInfo: AnimeInfo? = null
    private var session: PlaybackSession? = null
    /** Bangumi 本篇小标题（集号 → 标题）；播放源集名多为纯数字，展示标题优先用它 */
    private var bangumiEpisodeTitles: Map<Int, String> = emptyMap()

    private var probes: List<SourceProbe> = emptyList()
    /** 当前关键词的全量探测是否已完成：未完成时再次打开换源抽屉会从缓存续测剩余源 */
    private var probesComplete = false

    private var prepareJob: Job? = null
    private var pickerJob: Job? = null
    private var playJob: Job? = null
    private var danmakuJob: Job? = null
    private var sniffRun: SniffRun? = null
    private var firstFrameJob: Job? = null
    private var pendingStartPositionMs: Long = route.startPositionMs.coerceAtLeast(0L)

    init {
        viewModelScope.launch {
            controller.events.collect { event ->
                when (event) {
                    PlaybackEvent.FirstFrameRendered -> onFirstFrameRendered()
                    is PlaybackEvent.Failed -> failPlayback("播放失败（${event.errorCodeName}）")
                }
            }
        }
        viewModelScope.launch {
            controller.state.collect { state -> historyRecorder.onState(state, ::buildHistoryEntry) }
        }
        viewModelScope.launch {
            // 弹幕设置只有一块事实源：仓库变化就回填界面，开关 / 样式 / 设置页始终同一份
            userSettingsRepository.settings
                .map { it.danmaku }
                .distinctUntilChanged()
                .collect { settings ->
                    _uiState.update { it.copy(danmakuSettings = settings) }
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
                if (anime == null) {
                    if (!prepared) showPrepareError("未找到番剧信息")
                    return@collect
                }
                animeInfo = AnimeInfo(anime.title, anime.coverUrl)
                keyword = anime.searchKeyword
                _uiState.update { it.copy(animeTitle = anime.title) }
                if (!prepared) {
                    prepared = true
                    startPrepare(forceRefresh = false)
                }
            }
        }
    }

    // region 探源

    /** 探测全部启用源并按路由选择（无路由选择时取优先级最高的可用源） */
    private fun startPrepare(forceRefresh: Boolean) {
        if (keyword.isBlank()) {
            showPrepareError(if (animeInfo == null) "未找到番剧信息" else "缺少番名，无法搜索视频源")
            return
        }
        if (prepareJob?.isActive == true) return
        _uiState.update {
            it.copy(
                phase = PlayerPhase.Searching,
                isEpisodesLoading = true,
                episodesError = null,
                playbackError = null,
            )
        }
        prepareJob = viewModelScope.launch {
            try {
                val result = videoSourceRepository.probe(keyword, forceRefresh)
                probes = result
                probesComplete = true
                syncPickerIfVisible(result)
                selectFromProbe(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showPrepareError(e.message ?: "探测视频源失败")
            }
        }
    }

    /** 从探测结果里按路由偏好定位源 / 线路 / 集号，定位到就出流 */
    private fun selectFromProbe(result: List<SourceProbe>) {
        val ready = result.filterIsInstance<SourceProbe.Ready>()
        // 优先按源 id 定位；旧观看历史没有 sourceId 时按源名兜底，再退回优先级最高的可用源
        val chosen = ready.firstOrNull { it.sourceId == route.sourceId }
            ?: ready.firstOrNull { it.sourceName == route.sourceName }
            ?: ready.firstOrNull()
        if (chosen == null) {
            showPrepareError("没有可用的视频源")
            return
        }
        // 优先按线路名定位；旧历史没有线路名时按记录里的集地址反查所属线路，最后退回第一条线路
        val line = chosen.lines.firstOrNull { it.name == route.lineName }
            ?: chosen.lines.firstOrNull { candidate -> candidate.episodes.any { it.url == route.episodeId } }
            ?: chosen.lines.firstOrNull()
        if (line == null) {
            showPrepareError("该视频源没有线路")
            return
        }
        // 以记录里的集地址为准定位集号（线路里顺序变化也能回到同一集）；找不到再用集号
        val episodeNumber = line.episodes.indexOfFirst { it.url == route.episodeId }
            .takeIf { it >= 0 }
            ?.plus(1)
            ?: route.episodeNumber
        applySelection(chosen, line, episodeNumber, startPositionMs = route.startPositionMs)
    }

    /** 探源失败：一次性提示 + 选集区空态（可重试），抽屉开着时同步收起加载态 */
    private fun showPrepareError(message: String) {
        _uiState.update { current ->
            current.copy(
                phase = PlayerPhase.Idle,
                isEpisodesLoading = false,
                episodesError = message,
                playbackError = message,
                playbackPicker = if (current.playbackPicker.visible) {
                    current.playbackPicker.copy(isLoading = false, errorMessage = message)
                } else {
                    current.playbackPicker
                },
            )
        }
    }

    /** 重试探源：清缓存后按当前关键词重来一遍 */
    fun onRetryPrepare() {
        startPrepare(forceRefresh = true)
    }

    // endregion

    // region 选集与出流

    /** 应用一次「源 + 线路 + 集号」选择：刷新选集网格并按该集出流 */
    private fun applySelection(
        source: SourceProbe.Ready,
        line: VideoLine,
        episodeNumber: Int,
        startPositionMs: Long = 0L,
    ) {
        val items = buildEpisodeItems(line)
        if (items.isEmpty()) {
            showPrepareError("该线路没有剧集")
            return
        }
        // 换源 / 换线路前先把旧源旧线路下的当前进度落盘
        flushWatchHistory()
        val target = items[(episodeNumber - 1).coerceIn(0, items.lastIndex)]
        // 集号被线路集数夹到别的集时，旧进度不再适用，从 0 开始
        val start = if (target.number == episodeNumber) startPositionMs else 0L
        session = PlaybackSession(
            sourceId = source.sourceId,
            sourceName = source.sourceName,
            line = line,
            episodeNumber = target.number,
            episodeId = target.id,
            episodeTitle = target.title,
        )
        pendingStartPositionMs = start
        _uiState.update {
            it.copy(
                sourceName = source.sourceName,
                lineName = line.name,
                isEpisodesLoading = false,
                episodesError = null,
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
        val active = session ?: return
        playJob?.cancel()
        clearSniff()
        firstFrameJob?.cancel()
        loadDanmaku(active.episodeNumber)
        // 新的一轮出流开始就停掉旧声音：解析遮罩是不透明黑底，底下不能再有旧视频在播
        controller.pause()
        _uiState.update { it.copy(phase = PlayerPhase.Preparing, playbackError = null) }
        val startMs = pendingStartPositionMs
        playJob = viewModelScope.launch {
            try {
                when (val plan = videoStreamRepository.plan(active.sourceId, lineName, episodeUrl)) {
                    is VideoStreamPlan.Native -> {
                        startNative(plan.stream, startMs, active.cacheKey)
                        awaitFirstFrame()
                    }
                    is VideoStreamPlan.Web -> beginSniff(active, episodeUrl, plan)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: VideoSourceException) {
                failPlayback(e.reason.label())
            } catch (e: Exception) {
                failPlayback(e.message ?: "出流失败")
            }
        }
    }

    private fun startNative(stream: VideoStream, startPositionMs: Long, cacheKey: String) {
        controller.play(
            url = stream.url,
            mimeType = if (stream.kind == VideoStreamKind.Hls) PlaybackController.MIME_HLS else null,
            headers = stream.headers,
            startPositionMs = startPositionMs,
            cacheKey = cacheKey,
        )
    }

    /** 流交给 Media3 后进入 Starting：首帧事件或超时兜底才转 Playing */
    private fun awaitFirstFrame() {
        _uiState.update { it.copy(phase = PlayerPhase.Starting) }
        firstFrameJob?.cancel()
        firstFrameJob = viewModelScope.launch {
            delay(FIRST_FRAME_TIMEOUT_MILLIS)
            if (_uiState.value.phase is PlayerPhase.Starting) {
                _uiState.update { it.copy(phase = PlayerPhase.Playing) }
            }
        }
    }

    private fun onFirstFrameRendered() {
        if (_uiState.value.phase !is PlayerPhase.Starting) return
        firstFrameJob?.cancel()
        _uiState.update { it.copy(phase = PlayerPhase.Playing) }
    }

    /** Web 计划：插件源开嗅探会话挂隐藏 WebView；API 源给的页面只能显式网页（暂未实现） */
    private suspend fun beginSniff(
        active: PlaybackSession,
        episodeUrl: String,
        web: VideoStreamPlan.Web,
    ) {
        when (val start = videoStreamRepository.beginSniff(active.sourceId, active.lineName, episodeUrl, web)) {
            is SniffStart.Active -> {
                val run = SniffRun(start.session, web.pageUrl, active.cacheKey)
                sniffRun = run
                _uiState.update {
                    it.copy(phase = PlayerPhase.Sniffing(web.pageUrl, web.userAgent), playbackError = null)
                }
                run.timeoutJob = viewModelScope.launch {
                    delay(SNIFF_TIMEOUT_MILLIS)
                    if (sniffRun !== run) return@launch
                    clearSniff()
                    _uiState.update { it.copy(phase = PlayerPhase.Idle, playbackError = "解析播放地址超时") }
                }
            }
            is SniffStart.WebPage -> _uiState.update {
                it.copy(phase = PlayerPhase.Idle, playbackError = "该源只支持网页播放（暂未实现）")
            }
        }
    }

    /** 隐藏 WebView 的网络层预筛：明显不是视频的请求不往上报 */
    fun isNetworkCandidate(url: String, headers: Map<String, String>): Boolean =
        sniffRun?.session?.mayBeStream(url, headers) ?: false

    /** WebView 嗅探上报一条原始候选；校验通过后把流交给 Media3，等首帧再撤遮罩 */
    fun onWebCandidate(pageKey: String, candidate: StreamCandidate) {
        val run = sniffRun ?: return
        if (pageKey != run.pageUrl) return
        viewModelScope.launch {
            val stream = run.session.onCandidate(pageKey, candidate) ?: return@launch
            // 候选校验期间可能已切集 / 换源：只认发起这次嗅探的那一轮
            if (sniffRun !== run) return@launch
            clearSniff()
            startNative(stream, pendingStartPositionMs, run.cacheKey)
            awaitFirstFrame()
        }
    }

    private fun clearSniff() {
        sniffRun?.timeoutJob?.cancel()
        sniffRun = null
    }

    private fun failPlayback(message: String) {
        clearSniff()
        firstFrameJob?.cancel()
        _uiState.update { it.copy(phase = PlayerPhase.Idle, playbackError = message) }
    }

    // endregion

    // region 弹幕

    /**
     * 换集 / 换源时订阅当前集弹幕：先清空上一集时间轴并进入加载态，
     * 之后由仓库的缓存优先 / 过期刷新 / 失败降级结果持续回填。
     */
    private fun loadDanmaku(episodeNumber: Int) {
        danmakuJob?.cancel()
        val title = animeInfo?.title?.takeIf { it.isNotBlank() } ?: _uiState.value.animeTitle
        _uiState.update {
            it.copy(danmakuTimeline = DanmakuTimeline.Empty, danmakuStatus = DanmakuStatus.Loading)
        }
        if (title.isBlank()) {
            _uiState.update { it.copy(danmakuStatus = DanmakuStatus.Failed) }
            return
        }
        danmakuJob = viewModelScope.launch {
            danmakuRepository.observe(animeId, title, episodeNumber).collect { feed ->
                _uiState.update {
                    it.copy(danmakuTimeline = feed.timeline, danmakuStatus = feed.status)
                }
            }
        }
    }

    /** 弹幕设置变更的唯一写入口：先更新界面再整组落盘，仓库回流同一份值 */
    fun onDanmakuSettingsChange(settings: DanmakuSettings) {
        _uiState.update { it.copy(danmakuSettings = settings) }
        viewModelScope.launch { userSettingsRepository.setDanmaku(settings) }
    }

    // endregion

    // region 选集与小标题

    fun onTabSelect(tab: PlayerTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun onDanmakuToggle() {
        val current = _uiState.value.danmakuSettings
        onDanmakuSettingsChange(current.copy(enabled = !current.enabled))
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
        playEpisodeAt(_uiState.value.currentEpisodeNumber - 1)
    }

    /** 全屏「下一集」：末集时不在范围里，直接忽略 */
    fun onNextEpisode() {
        playEpisodeAt(_uiState.value.currentEpisodeNumber + 1)
    }

    /** 切到指定集号并出流：集号越界忽略；点正在播 / 解析的这一集不重来（失败停在 Idle 时允许重试） */
    private fun playEpisodeAt(episodeNumber: Int) {
        val active = session ?: return
        val target = active.line.episodes.getOrNull(episodeNumber - 1) ?: return
        if (episodeNumber == active.episodeNumber && _uiState.value.phase !is PlayerPhase.Idle) return
        // 切集前把上一集的进度落盘（此时 session 还是上一集的）
        flushWatchHistory()
        session = active.copy(
            episodeNumber = episodeNumber,
            episodeId = target.url,
            episodeTitle = resolveEpisodeTitle(episodeNumber, target.title),
        )
        pendingStartPositionMs = 0L
        _uiState.update { it.copy(selectedEpisodeId = target.url, currentEpisodeNumber = episodeNumber) }
        playEpisode(target.url, active.lineName)
    }

    /**
     * 剧集小标题刷新（Bangumi 小标题到达 / 缓存变化）后，把当前线路的选集标题与当前集小标题同步过去；
     * 当前集小标题变了就立刻回写历史，不等下一次进度节流。
     */
    private fun applyEpisodeTitles() {
        val active = session ?: return
        val items = buildEpisodeItems(active.line)
        val title = items.firstOrNull { it.id == active.episodeId }?.title
        val changed = title != active.episodeTitle
        if (changed) session = active.copy(episodeTitle = title)
        _uiState.update { if (it.episodes == items) it else it.copy(episodes = items) }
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

    // endregion

    // region 换源抽屉

    /** 点标签栏的源名胶囊：打开与详情页共用的选择抽屉；探测未完成时从缓存续测剩余源 */
    fun onSourceClick() {
        _uiState.update { current ->
            current.copy(
                playbackPicker = current.playbackPicker.copy(
                    visible = true,
                    probes = probes,
                    selectedSourceId = session?.sourceId,
                    selectedLineName = session?.lineName,
                    isLoading = !probesComplete,
                    errorMessage = null,
                ),
            )
        }
        if (probesComplete) return
        if (keyword.isBlank()) {
            _uiState.update {
                it.copy(
                    playbackPicker = it.playbackPicker.copy(
                        isLoading = false,
                        errorMessage = "缺少番名，无法搜索视频源",
                    ),
                )
            }
            return
        }
        // 首次探源在跑时由它完成后同步进抽屉；已有抽屉探测在跑也不重复发起
        if (prepareJob?.isActive == true || pickerJob?.isActive == true) return
        pickerJob = viewModelScope.launch { probeForPicker(forceRefresh = false) }
    }

    fun onPickerDismiss() {
        pickerJob?.cancel()
        pickerJob = null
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
        pickerJob?.cancel()
        pickerJob = null
        _uiState.update { it.copy(playbackPicker = it.playbackPicker.copy(visible = false, isLoading = false)) }
        applySelection(source, line, session?.episodeNumber ?: route.episodeNumber, startPositionMs = resumePosition)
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
            probesComplete = true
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

    /** 首次探源完成时，若换源抽屉正开着就把结果同步进去（不另发一轮请求） */
    private fun syncPickerIfVisible(result: List<SourceProbe>) {
        _uiState.update { current ->
            if (current.playbackPicker.visible) {
                current.copy(playbackPicker = current.playbackPicker.withProbes(result, loading = false))
            } else {
                current
            }
        }
    }

    // endregion

    // region 播放控制与历史

    fun onPlaybackErrorShown() {
        _uiState.update { it.copy(playbackError = null) }
    }

    /**
     * 离开前台（退后台 / 返回上一页）：立刻落盘当前进度并暂停声音，
     * 不等周期节流，也不让视频在后台继续出声。
     */
    fun onLeaveForeground() {
        flushWatchHistory()
        controller.pause()
    }

    /**
     * 立即把当前播放位置写回观看历史，不等周期节流。
     *
     * 触发点：暂停、退到后台、离开 / 销毁播放页、切集、换源、拖动进度；
     * 平时仍由 [PlaybackHistoryRecorder] 周期兜底。
     */
    fun flushWatchHistory() {
        historyRecorder.flush(controller.state.value, ::buildHistoryEntry)
    }

    /** 用当前会话快照拼一条历史记录；番名未知或尚无会话时返回 null（不写） */
    private fun buildHistoryEntry(
        positionMs: Long,
        durationMs: Long,
        updatedAtEpochMs: Long,
    ): WatchHistory? {
        val active = session ?: return null
        val info = animeInfo ?: return null
        if (info.title.isBlank()) return null
        return WatchHistory(
            animeId = animeId,
            episodeId = active.episodeId,
            animeTitle = info.title,
            episodeNumber = active.episodeNumber,
            episodeTitle = active.episodeTitle.orEmpty(),
            coverUrl = info.coverUrl,
            sourceId = active.sourceId,
            sourceName = active.sourceName,
            lineName = active.lineName,
            positionMs = positionMs,
            durationMs = durationMs,
            updatedAtEpochMs = updatedAtEpochMs,
        )
    }

    override fun onCleared() {
        flushWatchHistory()
        controller.pause()
    }

    // endregion
}

/** 当前「源 + 线路 + 集」快照：切集只换这份，历史回写与出流都只读它 */
private data class PlaybackSession(
    val sourceId: String,
    val sourceName: String,
    val line: VideoLine,
    val episodeNumber: Int,
    val episodeId: String,
    val episodeTitle: String?,
) {
    val lineName: String get() = line.name

    /** 媒体缓存标识：源 + 线路 + 集，同一集换签名重新出流也能命中本集缓存 */
    val cacheKey: String get() = "$sourceId|$lineName|$episodeId"
}

/** 番剧展示信息：标题与封面，历史回写用 */
private data class AnimeInfo(
    val title: String,
    val coverUrl: String?,
)

/** 一次网页嗅探运行：持有会话、页面与超时任务；回调回来时按实例身份确认仍是这一轮 */
private class SniffRun(
    val session: SniffSession,
    val pageUrl: String,
    val cacheKey: String,
) {
    var timeoutJob: Job? = null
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
