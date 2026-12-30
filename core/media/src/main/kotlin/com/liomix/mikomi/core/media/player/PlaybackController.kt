package com.liomix.mikomi.core.media.player

import android.content.Context
import android.graphics.Bitmap
import android.view.TextureView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 播放器的对外状态：页面与 ViewModel 只订阅它，不直接接触 ExoPlayer。
 */
data class PlaybackState(
    val isPlaying: Boolean = false,
    /** 缓冲中（含首次起播）；由 ExoPlayer 的 STATE_BUFFERING 驱动，暂停时恒为 false。 */
    val isBuffering: Boolean = false,
    /** 正在拉取媒体数据（暂停后仍会继续缓冲）；进度条据此在暂停时也刷新已缓冲段 */
    val isLoading: Boolean = false,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    /** 总时长；还不知道（或直播）时为 0。 */
    val durationMs: Long = 0L,
    val speed: Float = 1f,
)

/**
 * 播放器的一次性事件：没有回放（replay = 0），错过的事件属于已经离开的页面。
 */
sealed interface PlaybackEvent {

    /**
     * 第一帧真的画出来了。
     *
     * 这是「解析遮罩可以撤了」的唯一可靠信号：拿到地址只说明出流成功，
     * 地址到画面之间还隔着一次缓冲与解码，早撤一步就是黑屏。
     */
    data object FirstFrameRendered : PlaybackEvent

    /** 播放失败（解码/网络）：由 ViewModel 决定降级到网页嗅探，还是报给用户。 */
    data class Failed(val errorCodeName: String) : PlaybackEvent
}

/**
 * 全应用唯一的播放器控制器：独占 ExoPlayer，对外只暴露状态 + 命令。
 *
 * 这一层只做「把地址变成能播的东西」，不认识番剧、不认识视频源：
 * 传进来的是 `https://…/index.m3u8` 加一组请求头，出去的是解码后的画面。
 * 由 `PlayerModule` 以单例提供，生命周期跟着进程走，页面切换不重建播放器。
 *
 * 三个必须自己接手的点（缺一个就黑屏或没声音）：
 * 1. **HLS**：插件源给的几乎都是 m3u8，`DefaultMediaSourceFactory` 需要 classpath 上有
 *    `media3-exoplayer-hls`；已知类型时显式指定 mimeType，避免靠后缀猜；
 * 2. **请求头**：站点普遍校验 `Referer` / `User-Agent`，部分还要求页面阶段拿到的 Cookie，
 *    默认数据源不带这些，会直接 403；
 * 3. **跨协议重定向**：站点常用 http→https 跳转，默认策略会拒绝，表现为「解析到地址但拉不动」。
 *
 * 线程约束：ExoPlayer 要求创建与所有调用都在主线程；本类的命令从页面/ViewModel（主线程）调，
 * 状态轮询与事件也留在主线程派发。
 */
class PlaybackController internal constructor(
    context: Context,
    private val mediaCache: PlaybackMediaCache,
) {

    private val appContext: Context = context.applicationContext

    /**
     * ExoPlayer 本体：只给同模块的 [PlayerSurface] 挂画面用；
     * ViewModel 一律走本类的命令与 [state]，拿不到它。
     */
    internal val exoPlayer: ExoPlayer = ExoPlayer.Builder(appContext)
        // 走系统音频焦点：别的应用在放音乐时让路，本机拿到焦点后再出声
        .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ true)
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    MIN_BUFFER_MS,
                    MAX_BUFFER_MS,
                    BUFFER_FOR_PLAYBACK_MS,
                    BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
                )
                // 回看缓冲：往回拖进度条时直接从内存回放，不用重新请求分片
                .setBackBuffer(BACK_BUFFER_MS, /* retainBackBufferFromKeyframe = */ true)
                .build(),
        )
        .build()

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<PlaybackEvent>(extraBufferCapacity = EVENT_BUFFER_CAPACITY)
    val events: SharedFlow<PlaybackEvent> = _events.asSharedFlow()

    /** 进度轮询与事件派发的作用域：单例跟着进程走，不需要取消。 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val listener = object : Player.Listener {

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onIsLoadingChanged(isLoading: Boolean) {
            _state.update { it.copy(isLoading = isLoading) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val duration = if (playbackState == Player.STATE_READY) {
                exoPlayer.duration.knownDuration()
            } else {
                null
            }
            _state.update { current ->
                current.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = duration ?: current.durationMs,
                )
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            _state.update { it.copy(speed = playbackParameters.speed) }
        }

        override fun onRenderedFirstFrame() {
            _events.tryEmit(PlaybackEvent.FirstFrameRendered)
        }

        override fun onPlayerError(error: PlaybackException) {
            _events.tryEmit(PlaybackEvent.Failed(error.errorCodeName))
        }
    }

    init {
        exoPlayer.addListener(listener)
        scope.launch {
            // 播放中或仍在拉取数据时轮询：暂停后 ExoPlayer 仍会继续缓冲，
            // 这段期间进度条也要刷新已缓冲段；完全空闲（暂停且不加载）才停。
            state.map { it.isPlaying || it.isLoading }.distinctUntilChanged().collectLatest { active ->
                if (!active) return@collectLatest
                while (true) {
                    syncProgress()
                    delay(PROGRESS_INTERVAL_MS)
                }
            }
        }
    }

    /**
     * 装载并开始播放一条流（唯一装载入口）。
     *
     * 每次装载都按这一条流的请求头现建数据源：请求头（尤其 Cookie / Referer）是按这一条流算的，
     * 复用上一次的工厂会把上一集的鉴权带过来，表现为「换集后 403」。
     *
     * @param mimeType 已知类型（HLS 传 [MIME_HLS]）；不确定传 null，交给 ExoPlayer 自己嗅探
     * @param headers 请求头：User-Agent / Referer / Cookie（出流层算好的）
     * @param startPositionMs 从这个位置续播（换源/换线路保留进度；切集传 0）
     * @param cacheKey 媒体标识（如「源|线路|集」）：同一集已播数据走本地缓存回放；空表示不缓存
     */
    fun play(
        url: String,
        mimeType: String? = null,
        headers: Map<String, String> = emptyMap(),
        startPositionMs: Long = 0L,
        cacheKey: String? = null,
    ) {
        val item = MediaItem.Builder()
            .setUri(url)
            .apply { mimeType?.let(::setMimeType) }
            .build()
        exoPlayer.setMediaSource(mediaSource(item, headers, cacheKey))
        exoPlayer.prepare()
        if (startPositionMs > 0L) exoPlayer.seekTo(startPositionMs)
        exoPlayer.playWhenReady = true
        // 进度立刻回到起点：不等第一次轮询，否则进度条会先闪一下上一条流的位置。
        _state.update {
            it.copy(
                isBuffering = true,
                isLoading = true,
                positionMs = startPositionMs.coerceAtLeast(0L),
                bufferedPositionMs = startPositionMs.coerceAtLeast(0L),
                durationMs = 0L,
            )
        }
    }

    /**
     * 播放 / 暂停切换（用户按播放键）。
     *
     * 以播放器当前实际是否在播为准，不看页面记的旧状态——状态只是展示，不是判决。
     */
    /**
     * 切换播放 / 暂停：以播放意图 `playWhenReady` 为准，缓冲中按暂停也立即生效
     * （`isPlaying` 在缓冲期恒为 false，按它判断会把「想暂停」错当成「想播放」）。
     *
     * @return 切换后是否处于「要播放」状态，供调用方立即更新图标，不等轮询
     */
    fun togglePlayPause(): Boolean {
        val play = !exoPlayer.playWhenReady
        exoPlayer.playWhenReady = play
        return play
    }

    /**
     * 暂停（离开播放页时调用）。
     *
     * 不重置：播放器是前台单实例，返回再进来应当接着看；但退回详情页还在出声是真事故。
     */
    fun pause() {
        exoPlayer.pause()
    }

    /** 跳转。暂停或缓冲时轮询不走，这里立即回写一次状态，进度条才跟手。 */
    fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        exoPlayer.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    /** 倍速。 */
    fun setSpeed(speed: Float) {
        exoPlayer.setPlaybackSpeed(speed)
        _state.update { it.copy(speed = speed) }
    }

    /** 画面帧来源：由 [PlayerSurface] 挂载 / 卸载时登记，截图只从这里取当前纯视频帧 */
    private var frameSource: TextureView? = null

    internal fun attachFrameSource(view: TextureView?) {
        if (view != null) frameSource = view
    }

    internal fun detachFrameSource(view: TextureView?) {
        if (view != null && frameSource === view) frameSource = null
    }

    /**
     * 抓取当前纯视频帧（TextureView 画面，不含控件、遮罩与手势缩放）。
     * 需在主线程调用；画面未挂载或还没有可用帧时返回 null。
     */
    fun captureFrame(): Bitmap? = frameSource?.takeIf { it.isAvailable }?.bitmap

    /** 停止并清空当前这条流（换集/重试前调用）：进度与时长都不该留着上一条流的信息。 */
    fun reset() {
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        _state.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                isLoading = false,
                positionMs = 0L,
                bufferedPositionMs = 0L,
                durationMs = 0L,
            )
        }
    }

    /** 进度轮询：`Player.Listener` 不给进度事件，只能读当前值。 */
    private fun syncProgress() {
        val duration = exoPlayer.duration.knownDuration()
        _state.update { current ->
            current.copy(
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                bufferedPositionMs = exoPlayer.bufferedPosition.coerceAtLeast(0L),
                durationMs = duration ?: current.durationMs,
            )
        }
    }

    /**
     * 数据源按这一条流的请求头现建；外层包 `DefaultDataSource` 是为了兼容本地/asset 地址。
     */
    private fun mediaSource(item: MediaItem, headers: Map<String, String>, cacheKey: String?): MediaSource {
        val httpFactory = DefaultHttpDataSource.Factory()
            // 不从 setUserAgent 走：UA 与 Referer 一起来自出流层，统一放请求头里，
            // 免得两处都设、结果取决于谁覆盖谁。
            .setDefaultRequestProperties(headers)
            .setConnectTimeoutMs(STREAM_TIMEOUT_MS)
            .setReadTimeoutMs(STREAM_TIMEOUT_MS)
            .setAllowCrossProtocolRedirects(true)
        val upstream = DefaultDataSource.Factory(appContext, httpFactory)
        return DefaultMediaSourceFactory(mediaCache.wrap(upstream, cacheKey)).createMediaSource(item)
    }

    /** `C.TIME_UNSET` 与 0 都算「还不知道」，保持调用方上一次的值。 */
    private fun Long.knownDuration(): Long? = takeIf { it != C.TIME_UNSET && it > 0L }

    companion object {

        /** HLS 播放列表的 mimeType：出流层知道是 Hls 时显式给，省得 ExoPlayer 靠后缀猜。 */
        const val MIME_HLS = MimeTypes.APPLICATION_M3U8

        /** 进度轮询间隔：200ms 是「进度条看起来连续」与「不空烧 CPU」的折中。 */
        private const val PROGRESS_INTERVAL_MS = 200L

        /** 流地址普遍在墙外，给 20 秒；再久用户也在等首帧，不如早点报错。 */
        private const val STREAM_TIMEOUT_MS = 20_000

        /**
         * 缓冲水位：Media3 默认 min = max = 50s，长番里进度条上的已缓冲段只有约 3%，
         * 播放时它跟着滑块一起走、暂停后也已经顶满不再变化，看起来像“没动”。
         * 放宽到最低 20s、最多预取 3 分钟：进度条能明显看到缓冲越走越远，暂停也会继续缓冲。
         */
        private const val MIN_BUFFER_MS = 20_000
        private const val MAX_BUFFER_MS = 180_000
        private const val BUFFER_FOR_PLAYBACK_MS = 1_000
        private const val BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 2_000

        /**
         * 回看缓冲：保留最近 60 秒已加载的媒体数据（从关键帧起保留，回拖解码更稳），
         * 往回拖进度条时直接内存回放；默认 0 会丢弃已播数据，长距离回拖只能重新请求。
         */
        private const val BACK_BUFFER_MS = 60_000

        private const val EVENT_BUFFER_CAPACITY = 4
    }
}
