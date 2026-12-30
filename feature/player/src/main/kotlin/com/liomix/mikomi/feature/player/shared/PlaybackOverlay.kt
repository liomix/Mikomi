package com.liomix.mikomi.feature.player.shared

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.component.Loading
import com.liomix.mikomi.core.component.R as ComponentR
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.media.player.PlaybackController
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

// 行内播放区与全屏播放共用的浮层控件：尺寸、渐隐、进度条、按钮与显隐状态都在这里写一次。

/** 画面上的文字永远是白色：视频内容颜色不可控，不跟日 / 夜主题翻转 */
internal val MediaContent = Color.White

/** 顶部 / 底部暗色渐隐：白字压在任何画面上都读得清 */
internal val TopScrim = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.55f),
    1f to Color.Transparent,
)

internal val BottomScrim = Brush.verticalGradient(
    0f to Color.Transparent,
    1f to Color.Black.copy(alpha = 0.65f),
)

/** 控件触控区（48dp 下限） */
internal val ControlTouchSize = 48.dp

/**
 * 行内控制栏四角按钮的横向触控宽度：窄于 48dp，把省下的宽度让给进度条与标题；
 * 图标中心仍落在距屏边 24dp（[ControlTouchSize] / 2）的同一条中轴线上。
 */
internal val SideControlHitWidth = 32.dp
internal val SideControlInset = (ControlTouchSize - SideControlHitWidth) / 2

/**
 * 按钮触控盒里图标两侧的留白：触控盒 − 图标（[IconSize.Medium]），左右各 14dp。
 *
 * 按钮的可视图标比触控盒小一圈，所以「轨道端 ↔ 相邻内容」的视觉间距要把这圈留白算进去。
 */
internal val ControlIconInset = (ControlTouchSize - IconSize.Medium.dp) / 2

/** 播放页加载动画尺寸：比通用 LoadingDefaults.Size(64dp) 小一档，压在画面上不抢画面 */
internal val PlayerLoadingSize = 48.dp

/** 进度条自己的尺度：细轨道 + 圆滑块，触控区高度适当放大以便点击 */
internal val SeekBarHeight = 36.dp
internal val SeekBarTrackHeight = 4.dp
internal val SeekBarThumbRadius = 6.dp

/** 不可用（如首集没有上一集）的控件图标压暗比例 */
private const val DisabledControlAlpha = 0.38f

/** 播放中无操作多久自动隐藏控件 */
internal const val ControlsAutoHideMillis = 3_000L

/** 控件只关心起播、缓冲翻转，不订阅 200ms 的进度变化 */
internal data class PlaybackActivity(
    val isPlaying: Boolean,
    val isBuffering: Boolean,
)

/**
 * 画面浮层控件的显隐状态：播放中 3 秒无操作自动隐藏，暂停 / 解析 / 任何交互都会重新露出。
 *
 * 隐藏交给 `AnimatedVisibility`：退出组合后不再吃点击，点画面空白处再唤出。
 */
@Stable
internal class PlaybackOverlayState {

    var visible by mutableStateOf(true)
        private set

    /** 正在拖进度条：拖动期间不触发自动隐藏 */
    var isSeeking by mutableStateOf(false)
        private set

    /** 交互计数：每次交互自增，驱动自动隐藏的计时重新开始 */
    internal var interactionTick by mutableIntStateOf(0)
        private set

    fun show() {
        visible = true
    }

    fun hide() {
        visible = false
    }

    fun onInteraction() {
        visible = true
        interactionTick++
    }

    /** 点画面空白处：显示 → 收起；收起 → 露出并重新计时 */
    fun toggle() {
        if (visible) hide() else onInteraction()
    }

    fun onSeekingChanged(seeking: Boolean) {
        isSeeking = seeking
    }

    /** 双击暂停不呼出控件：让下一次「暂停自动露出」跳过 */
    private var suppressPauseReveal = false

    internal fun suppressNextPauseReveal() {
        suppressPauseReveal = true
    }

    internal fun consumeSuppressedPauseReveal(): Boolean {
        val suppressed = suppressPauseReveal
        suppressPauseReveal = false
        return suppressed
    }

    internal fun clearSuppressedPauseReveal() {
        suppressPauseReveal = false
    }
}

/**
 * 订阅播放器的起播 / 缓冲翻转并驱动 [PlaybackOverlayState] 的自动显隐。
 * 行内与全屏各自持有一份状态实例（各自显隐互不影响）。
 *
 * @param isResolving 正在解析播放地址：强制露出顶部控件（返回可用）
 * @param locked 全屏锁定：强制收起控件且不参与自动显隐计时
 */
@Composable
internal fun rememberPlaybackOverlayState(
    controller: PlaybackController,
    isResolving: Boolean,
    locked: Boolean = false,
): PlaybackOverlayState {
    val state = remember(controller) { PlaybackOverlayState() }
    val activity by remember(controller) {
        controller.state
            .map { PlaybackActivity(isPlaying = it.isPlaying, isBuffering = it.isBuffering) }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = PlaybackActivity(false, false))

    // 暂停 / 播放结束（非缓冲）时把控件露出来；双击暂停由手势层标记跳过，不呼出浮层
    LaunchedEffect(isResolving) {
        if (isResolving) state.show()
    }
    LaunchedEffect(activity.isPlaying, activity.isBuffering) {
        if (activity.isPlaying) {
            state.clearSuppressedPauseReveal()
        } else if (!activity.isBuffering && !state.consumeSuppressedPauseReveal()) {
            state.show()
        }
    }
    LaunchedEffect(locked) {
        if (locked) state.hide()
    }
    // 播放中 3 秒无操作自动淡出；任何点击 / 拖动都通过 interactionTick 重置计时
    LaunchedEffect(
        state.visible,
        activity.isPlaying,
        activity.isBuffering,
        state.interactionTick,
        state.isSeeking,
        locked,
    ) {
        if (state.visible && activity.isPlaying && !activity.isBuffering && !state.isSeeking && !locked) {
            delay(ControlsAutoHideMillis)
            state.hide()
        }
    }
    return state
}

/** 控件整体的淡入淡出：不改变布局位置，隐藏后退出组合、不再吃点击 */
@Composable
internal fun ControlsVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(Theme.motion.quickMs)),
        exit = fadeOut(tween(Theme.motion.quickMs)),
    ) {
        content()
    }
}

/**
 * 画面上的图标按钮：透明底 + 白色实心图标，无 Material 水波纹。
 *
 * 不复用 `core:component` 的 `IconButton(Plain)`：这里的底色是视频，图标只能固定白色，
 * 且行内控制栏需要窄于 48dp 的横向触控宽（[SideControlHitWidth]）与无波纹 —— 是画面控件的规则。
 * 顶栏 / 页面底色上的裸图标才走通用按钮组件。
 *
 * @param iconSize 图标档位：默认 [IconSize.Medium]，画面上的控件不宜抢视频本身
 * @param hitWidth 横向触控宽：默认 48dp；行内控制栏为让出进度条宽度可收窄
 * @param hitHeight 纵向触控高：默认 48dp；全屏底栏可收矮一档让图标更贴近进度条与底边
 * @param enabled 不可用时压暗且不响应点击（如首集没有上一集）
 */
@Composable
internal fun OverlayIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: IconSize = IconSize.Medium,
    hitWidth: Dp = ControlTouchSize,
    hitHeight: Dp = ControlTouchSize,
    enabled: Boolean = true,
) {
    // 画面上的控件是纯浮层：只要按下后图标本身的状态，不要 Material 水波纹
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(width = hitWidth, height = hitHeight)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        MikomiIcon(
            source = icon,
            contentDescription = contentDescription,
            tint = if (enabled) MediaContent else MediaContent.copy(alpha = DisabledControlAlpha),
            size = iconSize,
        )
    }
}

/** 时间：`当前位置 / 总时长`，等宽数字（秒数变化时文字宽度不跳）；未知时长为 `00:00`。 */
@Composable
internal fun PlaybackTimeText(
    positionMs: Long,
    durationMs: Long,
    modifier: Modifier = Modifier,
) {
    val positionSeconds = positionMs / 1_000L
    val durationSeconds = durationMs / 1_000L
    val label = remember(positionSeconds, durationSeconds) {
        val total = formatTime(durationSeconds)
        "${formatTime(positionSeconds)} / $total"
    }
    Text(
        text = label,
        modifier = modifier,
        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
        color = MediaContent,
        maxLines = 1,
        softWrap = false,
    )
}

/**
 * 一次进度拖动的状态：只记录手指拖到的比例，不改播放器；松手才真正 seek。
 *
 * 与播放器进度分离：已播段始终按真实位置绘制，拖动只移动滑块与时间读数，
 * 这样拖动时缓冲段（真实已缓冲范围）仍清晰可见。
 */
@Stable
internal class PlaybackScrubState {

    var fraction by mutableStateOf<Float?>(null)
        private set

    val isScrubbing: Boolean get() = fraction != null

    fun update(value: Float) {
        fraction = value
    }

    fun clear() {
        fraction = null
    }
}

/**
 * 按总时长归属拖动状态：换一条流（时长变了）时旧的拖动状态自动作废，
 * 并在离开组合时把外部「拖动中」标记复位，避免控件自动隐藏被卡住。
 */
@Composable
internal fun rememberPlaybackScrubState(
    durationMs: Long,
    onSeekingChanged: (Boolean) -> Unit,
): PlaybackScrubState {
    val changedNow by rememberUpdatedState(onSeekingChanged)
    val state = remember(durationMs) { PlaybackScrubState() }
    DisposableEffect(state) {
        onDispose { if (state.isScrubbing) changedNow(false) }
    }
    return state
}

/**
 * 细轨道进度条：白色半透明轨道 + 主题色已播段 + 较淡的已缓冲段 + 主题色圆滑块。
 *
 * 分层固定：轨道 → 缓冲（0..buffered，独立于滑块）→ 已播（0..played，始终取播放器真实位置）→ 滑块。
 * 拖动只移动滑块，不改写已播 / 缓冲两层，所以往缓冲前方拖时能清楚看到缓冲边界。
 *
 * 用 [Canvas] 自绘而不是 Material3 `Slider`：后者自带 48dp 高度、厚轨道与固定 thumb，
 * 压在视频画面上过重。点击定位与拖动跟手在同一个 `awaitEachGesture` 里完成，
 * 不拆两个 `pointerInput`（拆开会互相抢按下事件）。
 *
 * 坐标按轨道实际范围换算（两端各内缩一个滑块半径）：手指落在轨道端点就是 0 / 1，
 * 不会出现“拖到最右还差一截”的偏移。手势用 `finally` 收尾：正常松手提交 seek，
 * 指针取消或组合离开也会清掉拖动值并复位「拖动中」。
 *
 * 回调走 `rememberUpdatedState`：`pointerInput(Unit)` 不随重组重启，闭包里必须读到最新的那个。
 */
@Composable
internal fun PlaybackSeekBar(
    played: Float,
    buffered: Float,
    scrubState: PlaybackScrubState,
    enabled: Boolean,
    onInteraction: () -> Unit,
    onSeekingChanged: (Boolean) -> Unit,
    onSeek: (fraction: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val trackColor = MediaContent.copy(alpha = 0.30f)
    val activeColor = MaterialTheme.colorScheme.primary
    val bufferedColor = lerp(activeColor, Color.White, 0.45f)
    val playedFraction = played.coerceIn(0f, 1f)
    val bufferedFraction = buffered.coerceIn(0f, 1f)
    val shownFraction = (scrubState.fraction ?: playedFraction).coerceIn(0f, 1f)
    val onSeekNow by rememberUpdatedState(onSeek)
    val onInteractionNow by rememberUpdatedState(onInteraction)
    val onSeekingChangedNow by rememberUpdatedState(onSeekingChanged)
    val scrubStateNow by rememberUpdatedState(scrubState)

    Canvas(
        modifier = modifier
            .height(SeekBarHeight)
            .semantics {
                contentDescription = "播放进度"
                progressBarRangeInfo = ProgressBarRangeInfo(shownFraction, 0f..1f)
                if (enabled) {
                    setProgress { target ->
                        onSeekNow(target.coerceIn(0f, 1f))
                        true
                    }
                }
            }
            .then(
                if (enabled) {
                    Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val inset = SeekBarThumbRadius.toPx()
                            val trackSpan = size.width - inset * 2
                            if (trackSpan <= 0f) return@awaitEachGesture
                            fun fractionAt(x: Float): Float = ((x - inset) / trackSpan).coerceIn(0f, 1f)
                            var target = fractionAt(down.position.x)
                            down.consume()
                            onInteractionNow()
                            onSeekingChangedNow(true)
                            scrubStateNow.update(target)
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    target = fractionAt(change.position.x)
                                    if (!change.pressed) break
                                    scrubStateNow.update(target)
                                    change.consume()
                                }
                                onSeekNow(target)
                            } finally {
                                // 正常松手、指针取消或组合离开都收尾：清拖动值并复位「拖动中」
                                scrubStateNow.clear()
                                onSeekingChangedNow(false)
                            }
                        }
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        val centerY = size.height / 2f
        val thumbRadius = SeekBarThumbRadius.toPx()
        val trackStart = Offset(thumbRadius, centerY)
        val trackEnd = Offset(size.width - thumbRadius, centerY)
        val span = trackEnd.x - trackStart.x
        fun xAt(fraction: Float): Float = trackStart.x + span * fraction

        drawLine(
            color = trackColor,
            start = trackStart,
            end = trackEnd,
            strokeWidth = SeekBarTrackHeight.toPx(),
            cap = StrokeCap.Round,
        )
        // 缓冲段：独立于滑块，按真实已缓冲范围画在已播段之下
        if (bufferedFraction > 0f) {
            drawLine(
                color = bufferedColor,
                start = trackStart,
                end = Offset(xAt(bufferedFraction), centerY),
                strokeWidth = SeekBarTrackHeight.toPx(),
                cap = StrokeCap.Round,
            )
        }
        // 已播段：始终按播放器真实位置画，拖动只移动滑块，不改写已播进度
        if (playedFraction > 0f) {
            drawLine(
                color = activeColor,
                start = trackStart,
                end = Offset(xAt(playedFraction), centerY),
                strokeWidth = SeekBarTrackHeight.toPx(),
                cap = StrokeCap.Round,
            )
        }
        drawCircle(
            color = activeColor,
            radius = thumbRadius,
            center = Offset(xAt(shownFraction), centerY),
        )
    }
}

/** 解析中的画面状态层：不透明黑底 + 阶段加载动画 + 阶段文案，首帧出来才由外部卸下 */
@Composable
internal fun ResolvingIndicator(
    text: String,
    animationRes: Int,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Loading(
            modifier = Modifier.fillMaxSize(),
            animationRes = animationRes,
            size = PlayerLoadingSize,
            text = text,
            textColor = MaterialTheme.colorScheme.primary,
        )
    }
}

/** 秒 → `mm:ss`；超过一小时按 `h:mm:ss`。 */
internal fun formatTime(totalSeconds: Long): String {
    val safeSeconds = totalSeconds.coerceAtLeast(0L)
    val hours = safeSeconds / 3_600
    val minutes = safeSeconds % 3_600 / 60
    val seconds = safeSeconds % 60
    return if (hours > 0) {
        "$hours:${minutes.twoDigits()}:${seconds.twoDigits()}"
    } else {
        "${minutes.twoDigits()}:${seconds.twoDigits()}"
    }
}

private fun Long.twoDigits(): String = if (this < 10) "0$this" else toString()
