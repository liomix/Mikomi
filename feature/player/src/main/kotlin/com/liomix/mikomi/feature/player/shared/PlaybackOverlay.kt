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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

/**
 * 返回箭头的图标档位：按 svg 几何算出来对齐其他控件。
 *
 * 其他控件图标（更多 / 全屏 / 播放 / 暂停）的可见高度约占各自框的 18/24，
 * 按 [IconSize.Medium]（20dp）的框 → 约 15dp；返回折线只占 14/24（y 6..18 加 2 描边），
 * 同样 20dp 的框里只有约 11.7dp，显得小一圈。要齐平：20 × 18 / 14 ≈ 25.7 → 取 26dp。
 */
internal val BackIconSize = IconSize(26.dp)

/** 缓冲转圈的大小 */
internal val BufferingSize = 32.dp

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
}

/**
 * 订阅播放器的起播 / 缓冲翻转并驱动 [PlaybackOverlayState] 的自动显隐。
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

    // 暂停 / 播放结束（非缓冲）时把控件露出来；播放过程中不重复触发
    LaunchedEffect(isResolving) {
        if (isResolving) state.show()
    }
    LaunchedEffect(activity.isPlaying, activity.isBuffering) {
        if (!activity.isPlaying && !activity.isBuffering) state.show()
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
 * 不复用 `core:component` 的 `IconButton`：那个是主题色淡底的圆形按钮（用在页面底色上），
 * 而这里的底色是视频，只能透明、图标只能固定白色 —— 是组件自己的规则。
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
 * 细轨道进度条：白色半透明轨道 + 主题色已播段 + 主题色圆滑块，滑块右侧是较淡的已缓冲段。
 *
 * 用 [Canvas] 自绘而不是 Material3 `Slider`：后者自带 48dp 高度、厚轨道与固定 thumb，
 * 压在视频画面上过重。点击定位与拖动跟手在同一个 `awaitEachGesture` 里完成，
 * 不拆两个 `pointerInput`（拆开会互相抢按下事件）。
 *
 * 回调走 `rememberUpdatedState`：`pointerInput(Unit)` 不随重组重启，闭包里必须读到最新的那个。
 */
@Composable
internal fun PlaybackSeekBar(
    progress: Float,
    buffered: Float,
    enabled: Boolean,
    onScrub: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val trackColor = MediaContent.copy(alpha = 0.30f)
    val activeColor = MaterialTheme.colorScheme.primary
    val fraction = progress.coerceIn(0f, 1f)
    val onScrubNow by rememberUpdatedState(onScrub)
    val onCommitNow by rememberUpdatedState(onCommit)

    Canvas(
        modifier = modifier
            .height(SeekBarHeight)
            .semantics {
                contentDescription = "播放进度"
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                if (enabled) {
                    setProgress { target ->
                        onCommitNow(target.coerceIn(0f, 1f))
                        true
                    }
                }
            }
            .then(
                if (enabled) {
                    Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val width = size.width.toFloat()
                            if (width <= 0f) return@awaitEachGesture
                            fun fractionAt(x: Float): Float = (x / width).coerceIn(0f, 1f)
                            var target = fractionAt(down.position.x)
                            onScrubNow(target)
                            down.consume()
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                // 指针消失（手势被系统取消）也按当前值收尾，不能让拖动值挂在半路
                                if (change == null) {
                                    onCommitNow(target)
                                    break
                                }
                                target = fractionAt(change.position.x)
                                if (!change.pressed) {
                                    onCommitNow(target)
                                    break
                                }
                                onScrubNow(target)
                                change.consume()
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
        val thumbX = trackStart.x + (trackEnd.x - trackStart.x) * fraction
        val bufferedX = trackStart.x + (trackEnd.x - trackStart.x) * buffered.coerceIn(0f, 1f)

        drawLine(
            color = trackColor,
            start = trackStart,
            end = trackEnd,
            strokeWidth = SeekBarTrackHeight.toPx(),
            cap = StrokeCap.Round,
        )
        if (bufferedX > thumbX) {
            // 已缓冲段比主色浅一档（向白混合），纯半透明主色在黑色画面上会暗得几乎看不见
            drawLine(
                color = lerp(activeColor, Color.White, 0.45f),
                start = Offset(thumbX, centerY),
                end = Offset(bufferedX, centerY),
                strokeWidth = SeekBarTrackHeight.toPx(),
                cap = StrokeCap.Round,
            )
        }
        if (fraction > 0f) {
            drawLine(
                color = activeColor,
                start = trackStart,
                end = Offset(thumbX, centerY),
                strokeWidth = SeekBarTrackHeight.toPx(),
                cap = StrokeCap.Round,
            )
        }
        drawCircle(
            color = activeColor,
            radius = thumbRadius,
            center = Offset(thumbX, centerY),
        )
    }
}

/** 解析中的画面状态层：不透明黑底 + 转圈 + 「正在解析...」，首帧出来才由外部卸下 */
@Composable
internal fun ResolvingIndicator(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                modifier = Modifier.size(BufferingSize),
                color = MediaContent,
                strokeWidth = 2.dp,
            )
            Spacer(Modifier.height(Theme.spacing.sm))
            Text(
                text = "正在解析...",
                style = MaterialTheme.typography.labelMedium,
                color = MediaContent.copy(alpha = 0.8f),
            )
        }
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
