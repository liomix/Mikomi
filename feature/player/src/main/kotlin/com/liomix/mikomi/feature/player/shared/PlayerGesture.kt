package com.liomix.mikomi.feature.player.shared

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.os.SystemClock
import android.provider.Settings
import android.view.Window
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Glass
import com.liomix.mikomi.core.component.LottieIcon
import com.liomix.mikomi.core.component.LottiePlayback
import com.liomix.mikomi.core.component.ProgressBar
import com.liomix.mikomi.core.component.ProgressBarDefaults
import com.liomix.mikomi.core.component.ProgressBarStyle
import com.liomix.mikomi.core.component.R as ComponentR
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.media.player.PlaybackController
import com.liomix.mikomi.core.theme.GlassKind
import com.liomix.mikomi.core.theme.GlassRole
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** 双击反馈停留时长：足够看清图标，又不挡画面 */
private const val PLAY_PAUSE_FEEDBACK_MS = 650L

/** 长按倍速 */
private const val LONG_PRESS_SPEED = 2f

/** 双击判定窗口：第二下必须在窗口内且落在第一下附近 */
private const val DOUBLE_TAP_TIMEOUT_MS = 280L

/** 横向快滑 seek：滑满整块画面宽度对应的时长跨度 */
private const val SWIPE_SEEK_SPAN_MS = 5 * 60_000L

/** 双指缩放范围 */
private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 3f

/** 亮度 Lottie 总长 2s；亮度 0 时停在 0.98s（暗月），最亮回到 0s */
private const val BRIGHTNESS_LOTTIE_TOTAL_S = 2.0f
private const val BRIGHTNESS_LOTTIE_OFF_S = 0.98f
private const val BRIGHTNESS_LOTTIE_OFF_PROGRESS = BRIGHTNESS_LOTTIE_OFF_S / BRIGHTNESS_LOTTIE_TOTAL_S

/** 音量 Lottie 只播放 0.95s..3s 这一段（素材总长 3s） */
private const val VOLUME_LOTTIE_TOTAL_MS = 3.0f
private const val VOLUME_LOTTIE_START_MS = 0.95f
private const val VOLUME_LOTTIE_START_PROGRESS = VOLUME_LOTTIE_START_MS / VOLUME_LOTTIE_TOTAL_MS

/** 双击播放/暂停反馈圆直径 */
private val PlayPauseFeedbackSize = 72.dp

/** 顶部提示弹窗里图标尺寸 */
private val GestureIconSize = 28.dp

/** 亮度/音量进度条宽度 */
private val AdjustBarWidth = 112.dp

/**
 * 播放器手势的瞬时反馈状态：双击播放/暂停、长按倍速、亮度/音量调节、横向快滑预览、双指缩放。
 *
 * 手势识别在 [PlayerGestureLayer]，反馈绘制在 [PlayerGestureFeedback]，两者共享这一份状态。
 */
@Stable
internal class PlayerGestureState {

    var playPauseFeedback by mutableStateOf<PlayPauseFeedback?>(null)
    var speedBoostActive by mutableStateOf(false)
    var adjustFeedback by mutableStateOf<AdjustFeedback?>(null)
    var seekPreview by mutableStateOf<SeekPreview?>(null)

    /** 双指缩放：画面缩放倍数与平移量（绘制层读取，不触发重组） */
    var zoomScale by mutableFloatStateOf(1f)
    var zoomOffset by mutableStateOf(Offset.Zero)

    private var playPauseToken = 0

    fun showPlayPause(playing: Boolean) {
        playPauseToken += 1
        playPauseFeedback = PlayPauseFeedback(playing, playPauseToken)
    }

    fun clearPlayPause(token: Int) {
        if (playPauseFeedback?.token == token) playPauseFeedback = null
    }
}

internal data class PlayPauseFeedback(val playing: Boolean, val token: Int)

internal enum class AdjustKind { Brightness, Volume }

internal data class AdjustFeedback(val kind: AdjustKind, val level: Float)

internal data class SeekPreview(val targetMs: Long, val durationMs: Long)

private enum class GestureMode {
    Undecided,
    SeekSwipe,
    Adjust,
    LongPress,
    Zoom,
    Ignore,
}

/**
 * 播放器手势识别层：透明铺满画面，位于控件层之下（控件按钮优先收到点击）。
 *
 * 手势语义：
 * - 单击：显隐控件；全屏锁定时只负责唤出解锁胶囊；
 * - 双击：暂停 / 播放，居中弹出白色模拟毛玻璃图标；
 * - 长按：临时 2 倍速，松手恢复原倍速，顶部弹出倍速提示；
 * - 横向快滑：seek，居中 / 顶部显示该时刻预览与时间；
 * - 纵向快滑：左半屏调亮度、右半屏调音量，顶部弹出图标 + 进度条；
 * - 双指缩放：画面缩放（1x..3x），超出部分裁在画面内。
 *
 * @param enabled 解析 / 起播中禁用全部手势
 * @param locked 全屏锁定态：只响应单击唤出解锁胶囊
 */
@Composable
internal fun PlayerGestureLayer(
    controller: PlaybackController,
    state: PlayerGestureState,
    enabled: Boolean,
    locked: Boolean,
    onTap: () -> Unit,
    onUnlockHint: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val controllerNow by rememberUpdatedState(controller)
    val stateNow by rememberUpdatedState(state)
    val enabledNow by rememberUpdatedState(enabled)
    val lockedNow by rememberUpdatedState(locked)
    val onTapNow by rememberUpdatedState(onTap)
    val onUnlockHintNow by rememberUpdatedState(onUnlockHint)

    val context = LocalContext.current
    val adjuster = remember(context) { PlayerAdjuster(context) }
    DisposableEffect(adjuster) {
        onDispose { adjuster.restoreBrightness() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!enabledNow) return@awaitEachGesture
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val height = size.height.toFloat().coerceAtLeast(1f)
                    val slop = viewConfiguration.touchSlop

                    if (lockedNow) {
                        down.consume()
                        var moved = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if ((change.position - down.position).getDistance() > slop) moved = true
                            change.consume()
                            if (!change.pressed) break
                        }
                        if (!moved) onUnlockHintNow()
                        return@awaitEachGesture
                    }

                    down.consume()
                    val downTime = SystemClock.uptimeMillis()
                    val longPressAt = downTime + viewConfiguration.longPressTimeoutMillis
                    var mode = GestureMode.Undecided
                    var longPressed = false
                    var speedBeforeBoost = 1f
                    var seekStartMs = 0L
                    var seekDurationMs = 0L
                    var seekTargetMs = 0L
                    var adjustKind = AdjustKind.Brightness
                    var adjustStart = 0f

                    fun applySeekSwipe(dx: Float) {
                        val deltaMs = (dx / width * SWIPE_SEEK_SPAN_MS).roundToLong()
                        seekTargetMs = (seekStartMs + deltaMs).coerceIn(0L, seekDurationMs)
                        stateNow.seekPreview = SeekPreview(seekTargetMs, seekDurationMs)
                    }

                    fun applyAdjust(dy: Float) {
                        val level = (adjustStart - dy / height).coerceIn(0f, 1f)
                        when (adjustKind) {
                            AdjustKind.Brightness -> adjuster.setBrightness(level)
                            AdjustKind.Volume -> adjuster.setVolume(level)
                        }
                        stateNow.adjustFeedback = AdjustFeedback(adjustKind, level)
                    }

                    fun handleZoom(event: PointerEvent) {
                        val nextScale = (stateNow.zoomScale * event.calculateZoom()).coerceIn(MIN_ZOOM, MAX_ZOOM)
                        stateNow.zoomScale = nextScale
                        if (nextScale <= 1f) {
                            stateNow.zoomOffset = Offset.Zero
                        } else {
                            val pan = event.calculatePan()
                            val maxX = width * (nextScale - 1f) / 2f
                            val maxY = height * (nextScale - 1f) / 2f
                            stateNow.zoomOffset = Offset(
                                (stateNow.zoomOffset.x + pan.x).coerceIn(-maxX, maxX),
                                (stateNow.zoomOffset.y + pan.y).coerceIn(-maxY, maxY),
                            )
                        }
                        event.changes.forEach { it.consume() }
                    }

                    try {
                        while (true) {
                            val event = if (mode == GestureMode.Undecided && !longPressed) {
                                val remaining = (longPressAt - SystemClock.uptimeMillis()).coerceAtLeast(0L)
                                val next = withTimeoutOrNull(remaining) { awaitPointerEvent() }
                                if (next == null) {
                                    // 长按成立：临时 2 倍速，松手或取消时恢复
                                    longPressed = true
                                    mode = GestureMode.LongPress
                                    speedBeforeBoost = controllerNow.state.value.speed
                                    controllerNow.setSpeed(LONG_PRESS_SPEED)
                                    stateNow.speedBoostActive = true
                                    continue
                                }
                                next
                            } else {
                                awaitPointerEvent()
                            }

                            // 双指缩放优先于单指手势；长按过程中忽略第二指
                            if (event.changes.size >= 2 && mode != GestureMode.LongPress) {
                                if (mode != GestureMode.Zoom) {
                                    stateNow.seekPreview = null
                                    stateNow.adjustFeedback = null
                                    mode = GestureMode.Zoom
                                }
                                handleZoom(event)
                                if (event.changes.none { it.pressed }) break
                                continue
                            }

                            val change = event.changes.firstOrNull { it.id == down.id } ?: break

                            when (mode) {
                                GestureMode.Undecided -> {
                                    if (!change.pressed) {
                                        change.consume()
                                        // 单击 / 双击：抬手后等一个双击窗口
                                        val secondDown = withTimeoutOrNull(DOUBLE_TAP_TIMEOUT_MS) {
                                            awaitFirstDown(requireUnconsumed = false)
                                        }
                                        if (secondDown != null &&
                                            (secondDown.position - down.position).getDistance() <= slop * 4f
                                        ) {
                                            secondDown.consume()
                                            while (true) {
                                                val upEvent = awaitPointerEvent()
                                                val upChange = upEvent.changes.firstOrNull { it.id == secondDown.id } ?: break
                                                upChange.consume()
                                                if (!upChange.pressed) break
                                            }
                                            val willPlay = !controllerNow.state.value.isPlaying
                                            controllerNow.togglePlayPause()
                                            stateNow.showPlayPause(willPlay)
                                        } else {
                                            secondDown?.consume()
                                            onTapNow()
                                        }
                                        break
                                    }
                                    val dx = change.position.x - down.position.x
                                    val dy = change.position.y - down.position.y
                                    if (hypot(dx.toDouble(), dy.toDouble()) > slop) {
                                        if (abs(dx) >= abs(dy)) {
                                            val duration = controllerNow.state.value.durationMs
                                            if (duration > 0L) {
                                                mode = GestureMode.SeekSwipe
                                                seekStartMs = controllerNow.state.value.positionMs
                                                seekDurationMs = duration
                                                seekTargetMs = seekStartMs
                                                applySeekSwipe(dx)
                                            } else {
                                                mode = GestureMode.Ignore
                                            }
                                        } else {
                                            mode = GestureMode.Adjust
                                            adjustKind = if (down.position.x < width / 2f) {
                                                AdjustKind.Brightness
                                            } else {
                                                AdjustKind.Volume
                                            }
                                            adjustStart = when (adjustKind) {
                                                AdjustKind.Brightness -> adjuster.currentBrightness()
                                                AdjustKind.Volume -> adjuster.currentVolume()
                                            }
                                            applyAdjust(dy)
                                        }
                                        change.consume()
                                    }
                                }

                                GestureMode.SeekSwipe -> {
                                    change.consume()
                                    if (!change.pressed) {
                                        controllerNow.seekTo(seekTargetMs)
                                        break
                                    }
                                    applySeekSwipe(change.position.x - down.position.x)
                                }

                                GestureMode.Adjust -> {
                                    change.consume()
                                    if (!change.pressed) {
                                        stateNow.adjustFeedback = null
                                        break
                                    }
                                    applyAdjust(change.position.y - down.position.y)
                                }

                                GestureMode.LongPress, GestureMode.Zoom, GestureMode.Ignore -> {
                                    change.consume()
                                    if (!change.pressed) break
                                }
                            }
                        }
                    } finally {
                        if (longPressed) {
                            controllerNow.setSpeed(speedBeforeBoost)
                            stateNow.speedBoostActive = false
                        }
                        stateNow.seekPreview = null
                        stateNow.adjustFeedback = null
                    }
                }
            },
    )
}

/**
 * 手势瞬时反馈层：不拦截触摸，只按 [state] 画双击图标、顶部提示弹窗与 seek 预览。
 *
 * @param fullPreview 全屏时 seek 预览显示完整卡片；行内只显示紧凑时间胶囊
 */
@Composable
internal fun PlayerGestureFeedback(
    state: PlayerGestureState,
    fullPreview: Boolean,
    modifier: Modifier = Modifier,
) {
    val feedback = state.playPauseFeedback
    LaunchedEffect(feedback?.token) {
        if (feedback != null) {
            delay(PLAY_PAUSE_FEEDBACK_MS)
            state.clearPlayPause(feedback.token)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        PlayPauseIndicator(
            feedback = feedback,
            modifier = Modifier.align(Alignment.Center),
        )
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = Theme.spacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
        ) {
            AnimatedVisibility(
                visible = state.speedBoostActive,
                enter = fadeIn(tween(Theme.motion.quickMs)) + scaleIn(tween(Theme.motion.quickMs), initialScale = 0.9f),
                exit = fadeOut(tween(Theme.motion.quickMs)) + scaleOut(tween(Theme.motion.quickMs), targetScale = 0.9f),
            ) {
                SpeedBoostPopup()
            }
            val adjust = state.adjustFeedback
            AnimatedVisibility(
                visible = adjust != null,
                enter = fadeIn(tween(Theme.motion.quickMs)) + scaleIn(tween(Theme.motion.quickMs), initialScale = 0.9f),
                exit = fadeOut(tween(Theme.motion.quickMs)) + scaleOut(tween(Theme.motion.quickMs), targetScale = 0.9f),
            ) {
                // 退出动画期间保持最后一帧内容，不闪空
                var lastAdjust by remember { mutableStateOf<AdjustFeedback?>(null) }
                SideEffect { if (adjust != null) lastAdjust = adjust }
                lastAdjust?.let { AdjustPopup(it) }
            }
        }
        state.seekPreview?.let { preview ->
            SeekPreviewPopup(
                targetMs = preview.targetMs,
                durationMs = preview.durationMs,
                compact = !fullPreview,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

/** 双击播放 / 暂停：居中白色模拟毛玻璃圆 + 黑色图标 */
@Composable
private fun PlayPauseIndicator(
    feedback: PlayPauseFeedback?,
    modifier: Modifier = Modifier,
) {
    var lastPlaying by remember { mutableStateOf(true) }
    SideEffect { if (feedback != null) lastPlaying = feedback.playing }
    AnimatedVisibility(
        visible = feedback != null,
        modifier = modifier,
        enter = fadeIn(tween(Theme.motion.quickMs)) + scaleIn(tween(Theme.motion.quickMs), initialScale = 0.8f),
        exit = fadeOut(tween(Theme.motion.quickMs)) + scaleOut(tween(Theme.motion.quickMs), targetScale = 0.8f),
    ) {
        Glass(
            role = GlassRole.Overlay,
            kind = GlassKind.Simulated,
            shape = CircleShape,
            border = false,
            color = { Color.White },
            alpha = { 0.86f },
            modifier = Modifier.size(PlayPauseFeedbackSize),
        ) {
            MikomiIcon(
                source = if (lastPlaying) IconSource.PlayFilled else IconSource.Pause,
                contentDescription = null,
                size = IconSize.Large,
                tint = Color.Black,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

/** 长按倍速提示：黑玻璃底 + player_speed 动画图标 + 文案 */
@Composable
private fun SpeedBoostPopup(modifier: Modifier = Modifier) {
    MediaGlassPopup(modifier = modifier, shape = MaterialTheme.shapes.large) {
        Row(
            modifier = Modifier.padding(horizontal = Theme.spacing.md, vertical = Theme.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LottieIcon(
                resId = ComponentR.raw.player_speed,
                contentDescription = null,
                size = GestureIconSize,
                tint = null,
                playback = LottiePlayback.Play(),
            )
            Spacer(Modifier.width(Theme.spacing.sm))
            Text(
                text = "2x 倍速",
                style = MaterialTheme.typography.labelLarge,
                color = MediaContent,
                maxLines = 1,
            )
        }
    }
}

/** 亮度 / 音量调节提示：黑玻璃底 + 动画图标 + 横向进度条 */
@Composable
private fun AdjustPopup(
    feedback: AdjustFeedback,
    modifier: Modifier = Modifier,
) {
    MediaGlassPopup(modifier = modifier, shape = MaterialTheme.shapes.large) {
        Row(
            modifier = Modifier.padding(horizontal = Theme.spacing.md, vertical = Theme.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (feedback.kind) {
                // 亮度图标：亮度 0 在 0.98s 的暗月帧，最亮回到 0s
                AdjustKind.Brightness -> LottieIcon(
                    resId = ComponentR.raw.player_brightness,
                    contentDescription = null,
                    size = GestureIconSize,
                    tint = null,
                    playback = LottiePlayback.Driven {
                        (1f - feedback.level) * BRIGHTNESS_LOTTIE_OFF_PROGRESS
                    },
                )
                // 音量图标：只取 0.95s..3s 这段，音量 0 落在改后的 0 帧
                AdjustKind.Volume -> LottieIcon(
                    resId = ComponentR.raw.player_volume,
                    contentDescription = null,
                    size = GestureIconSize,
                    tint = null,
                    playback = LottiePlayback.Driven {
                        VOLUME_LOTTIE_START_PROGRESS +
                            feedback.level * (1f - VOLUME_LOTTIE_START_PROGRESS)
                    },
                )
            }
            Spacer(Modifier.width(Theme.spacing.sm))
            ProgressBar(
                progress = feedback.level,
                style = ProgressBarStyle.Overlay,
                height = ProgressBarDefaults.ThinHeight,
                width = AdjustBarWidth,
            )
        }
    }
}

/**
 * seek 预览：全屏显示「预览卡 + 当前时刻 / 总时长」，行内只显示紧凑时间胶囊。
 * 预览卡内暂时以大字时刻占位，后续接入缩略帧时只替换卡片内容。
 */
@Composable
internal fun SeekPreviewPopup(
    targetMs: Long,
    durationMs: Long,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val targetSeconds = targetMs / 1_000L
    val durationSeconds = durationMs / 1_000L
    val timeLabel = "${formatTime(targetSeconds)} / ${formatTime(durationSeconds)}"
    if (compact) {
        MediaGlassPopup(modifier = modifier, shape = MaterialTheme.shapes.medium) {
            Text(
                text = timeLabel,
                modifier = Modifier.padding(horizontal = Theme.spacing.md, vertical = Theme.spacing.xs),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = MediaContent,
                maxLines = 1,
                softWrap = false,
            )
        }
    } else {
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MediaGlassPopup(shape = MaterialTheme.shapes.large) {
                Box(
                    modifier = Modifier.size(width = 168.dp, height = 94.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = formatTime(targetSeconds),
                        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = MediaContent,
                    )
                }
            }
            Spacer(Modifier.height(Theme.spacing.xs))
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = MediaContent,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** 画面手势弹窗统一形态：黑色模拟毛玻璃底 + 白字 */
@Composable
private fun MediaGlassPopup(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    content: @Composable BoxScope.() -> Unit,
) {
    Glass(
        role = GlassRole.Overlay,
        kind = GlassKind.Simulated,
        shape = shape,
        border = false,
        color = { Color.Black },
        alpha = { 0.72f },
        modifier = modifier,
        content = content,
    )
}

/**
 * 亮度 / 音量调节器：亮度改当前 Activity 窗口亮度（离开播放页时恢复原值），
 * 音量直接改系统媒体音量。
 */
private class PlayerAdjuster(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val window: Window? = context.findActivity()?.window
    private val originalBrightness: Float = window?.attributes?.screenBrightness
        ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    private var brightnessChanged = false

    fun currentBrightness(): Float {
        val windowValue = window?.attributes?.screenBrightness ?: BRIGHTNESS_UNSET
        if (windowValue >= 0f) return windowValue.coerceIn(0f, 1f)
        val system = Settings.System.getInt(
            appContext.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS,
            DEFAULT_BRIGHTNESS_255,
        )
        return (system / 255f).coerceIn(0f, 1f)
    }

    fun setBrightness(level: Float) {
        val w = window ?: return
        brightnessChanged = true
        val attrs = w.attributes
        attrs.screenBrightness = level.coerceIn(0f, 1f)
        w.attributes = attrs
    }

    fun currentVolume(): Float {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
    }

    fun setVolume(level: Float) {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = (level.coerceIn(0f, 1f) * max).roundToInt().coerceIn(0, max)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
    }

    /** 离开播放页时把窗口亮度还给系统默认（-1）或原来的覆写值 */
    fun restoreBrightness() {
        if (!brightnessChanged) return
        val w = window ?: return
        val attrs = w.attributes
        attrs.screenBrightness = originalBrightness
        w.attributes = attrs
    }

    private companion object {
        const val BRIGHTNESS_UNSET = -1f
        const val DEFAULT_BRIGHTNESS_255 = 128
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
