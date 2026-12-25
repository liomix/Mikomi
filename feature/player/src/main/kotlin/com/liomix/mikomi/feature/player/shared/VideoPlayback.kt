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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.component.StatusBarIcons
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.media.player.PlaybackController
import com.liomix.mikomi.core.media.player.PlayerSurface
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme
import kotlinx.coroutines.delay
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** 视频区宽高比：16:9 铺满屏宽 */
private const val VIDEO_ASPECT_RATIO = 16f / 9f

/** 画面上的文字永远是白色：视频内容颜色不可控，不跟日/夜主题翻转 */
private val MediaContent = Color.White

/** 顶部 / 底部暗色渐隐：白字压在任何画面上都读得清 */
private val TopScrim = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.55f),
    1f to Color.Transparent,
)

private val BottomScrim = Brush.verticalGradient(
    0f to Color.Transparent,
    1f to Color.Black.copy(alpha = 0.65f),
)

/** 控件触控区（48dp 下限） */
private val ControlTouchSize = 48.dp

/**
 * 顶 / 底栏四角按钮的横向触控宽度：窄于 48dp，把省下的宽度让给进度条与标题；
 * 图标中心仍落在距屏边 24dp（[ControlTouchSize] / 2）的同一条中轴线上。
 */
private val SideControlHitWidth = 32.dp
private val SideControlInset = (ControlTouchSize - SideControlHitWidth) / 2

/**
 * 按钮触控盒里图标两侧的留白：触控盒 − 图标（[IconSize.Medium]），左右各 14dp。
 *
 * 按钮的可视图标比触控盒小一圈，所以「轨道端 ↔ 相邻内容」的视觉间距要把这圈留白算进去。
 */
private val ControlIconInset = (ControlTouchSize - IconSize.Medium.dp) / 2

/**
 * 返回箭头的图标档位：按 svg 几何算出来对齐其他控件。
 *
 * 其他控件图标（更多 / 全屏 / 播放 / 暂停）的可见高度约占各自框的 18/24，
 * 按 [IconSize.Medium]（20dp）的框 → 约 15dp；返回折线只占 14/24（y 6..18 加 2 描边），
 * 同样 20dp 的框里只有约 11.7dp，显得小一圈。要齐平：20 × 18 / 14 ≈ 25.7 → 取 26dp。
 */
private val BackIconSize = IconSize(26.dp)

/** 缓冲转圈的大小 */
private val BufferingSize = 32.dp

/** 进度条自己的尺度：细轨道 + 圆滑块，触控区高度适当放大以便点击 */
private val SeekBarHeight = 36.dp
private val SeekBarTrackHeight = 4.dp
private val SeekBarThumbRadius = 6.dp

/** 播放中无操作多久自动隐藏顶 / 底栏 */
private const val ControlsAutoHideMillis = 3_000L

/** 顶 / 底栏只关心起播、缓冲翻转，不订阅 200ms 的进度变化 */
private data class PlaybackActivity(
    val isPlaying: Boolean,
    val isBuffering: Boolean,
)

/**
 * 视频播放区：16:9 画面 + 顶部返回 / 标题 / 更多 + 底部播放 / 进度 / 时间 / 全屏。
 *
 * 播放区**不沉浸**：它从状态栏下方开始，状态栏那一条固定白底黑字
 * （[StatusBarIcons] 在离开页面时会还原成 App 全局的主题值）。
 *
 * 画面与控制层都只认 [controller]：命令直接交给它，进度只订阅它的状态，
 * 页面不需要自己拿 ExoPlayer。
 *
 * @param controller 全应用唯一的播放器控制器
 * @param title 顶栏标题（番名 / 集名）
 * @param onBack 左上角返回
 * @param onMoreClick 右上角「更多」
 * @param onToggleFullscreen 右下角全屏
 */
@Composable
fun VideoPlayback(
    controller: PlaybackController,
    title: String,
    onBack: () -> Unit,
    onMoreClick: () -> Unit,
    onToggleFullscreen: () -> Unit,
    /** 正在解析播放地址：画面区进入黑底状态层并显示「正在解析...」，底栏隐藏 */
    isResolving: Boolean = false,
    modifier: Modifier = Modifier,
    /**
     * 画面内容层插槽：压在视频画面上、但在解析状态层与顶 / 底控件之下。
     * 只用于隐藏 WebView 这类不直接出画面的运行内容。
     */
    contentOverlay: @Composable BoxScope.() -> Unit = {},
) {
    var controlsVisible by rememberSaveable { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var isSeeking by remember { mutableStateOf(false) }
    val activity by remember(controller) {
        controller.state
            .map { PlaybackActivity(isPlaying = it.isPlaying, isBuffering = it.isBuffering) }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = PlaybackActivity(isPlaying = false, isBuffering = false))
    val controlsNow by rememberUpdatedState(controlsVisible)

    // 暂停 / 播放结束（非缓冲）时把控件露出来；播放过程中不重复触发
    LaunchedEffect(isResolving) {
        if (isResolving) controlsVisible = true
    }
    LaunchedEffect(activity.isPlaying, activity.isBuffering) {
        if (!activity.isPlaying && !activity.isBuffering) {
            controlsVisible = true
        }
    }
    // 播放中 3 秒无操作自动淡出；任何点击 / 拖动都通过 interactionTick 重置计时
    LaunchedEffect(controlsVisible, activity.isPlaying, activity.isBuffering, interactionTick, isSeeking) {
        if (controlsVisible && activity.isPlaying && !activity.isBuffering && !isSeeking) {
            delay(ControlsAutoHideMillis)
            controlsVisible = false
        }
    }
    val markInteraction: () -> Unit = {
        controlsVisible = true
        interactionTick++
    }

    StatusBarIcons(dark = true)
    Column(
        modifier = modifier
            .fillMaxWidth()
            // 状态栏那一条的白底：视频不铺到状态栏后面，而是从它下方开始
            .background(Color.White),
    ) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(VIDEO_ASPECT_RATIO)
                .background(Color.Black),
        ) {
            // 1. 画面本体（PlayerSurface）
            PlayerSurface(controller = controller, modifier = Modifier.fillMaxSize())
            // 2. 手势层：点空白处切换控件显隐；解析期间停用，避免误触
            val resolvingNow by rememberUpdatedState(isResolving)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                if (resolvingNow) return@detectTapGestures
                                if (controlsNow) {
                                    controlsVisible = false
                                } else {
                                    controlsVisible = true
                                    interactionTick++
                                }
                            },
                        )
                    },
            )
            // 3. 内容层：外部运行内容（如隐藏 WebView），在画面之上、状态与控件之下
            contentOverlay()
            // 4. 状态层：解析时黑底「正在解析...」；否则仅缓冲时出转圈
            if (isResolving) {
                ResolvingIndicator(modifier = Modifier.fillMaxSize())
            } else if (activity.isBuffering) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(BufferingSize),
                    color = MediaContent,
                    strokeWidth = 2.dp,
                )
            }
            // 5. 控件层：始终在最上层；解析期间只保留顶栏（返回可用），底栏隐藏
            ControlsVisibility(
                visible = controlsVisible,
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                PlaybackTopBar(
                    title = title,
                    onBack = onBack,
                    onMoreClick = onMoreClick,
                    onInteraction = markInteraction,
                )
            }
            ControlsVisibility(
                visible = controlsVisible && !isResolving,
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                PlaybackBottomBar(
                    controller = controller,
                    onToggleFullscreen = onToggleFullscreen,
                    onInteraction = markInteraction,
                    onSeekingChanged = { isSeeking = it },
                )
            }
        }
    }
}

/** 控件整体的淡入淡出：不改变布局位置，隐藏后退出组合、不再吃点击 */
@Composable
private fun ControlsVisibility(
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

/** 顶栏：返回（无箭尾的单折角）+ 左对齐标题 + 更多。 */
@Composable
private fun PlaybackTopBar(
    title: String,
    onBack: () -> Unit,
    onMoreClick: () -> Unit,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(TopScrim)
            .padding(
                // 左右不留边距：返回 / 更多与底栏的播放 / 全屏共用同一条中轴线
                //（四角图标中心都在距屏边 [ControlTouchSize] / 2 = 24dp 处）
                top = Theme.spacing.xs,
                // 下边留得比上边大：渐隐有地方淡出去，标题也不会贴着渐隐的边
                bottom = Theme.spacing.xxl,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OverlayIconButton(
            icon = IconSource.Back,
            contentDescription = "返回",
            modifier = Modifier.padding(start = SideControlInset),
            iconSize = BackIconSize,
            hitWidth = SideControlHitWidth,
            onClick = {
                onInteraction()
                onBack()
            },
        )
        // 标题左缘从 40dp 起，与底栏进度条轨道左端对齐（返回按钮触控区收窄省掉了左侧留白）
        Text(
            text = title,
            modifier = Modifier
                .weight(1f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MediaContent,
            textAlign = TextAlign.Start,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        OverlayIconButton(
            icon = IconSource.More,
            contentDescription = "更多",
            modifier = Modifier.padding(end = SideControlInset),
            hitWidth = SideControlHitWidth,
            onClick = {
                onInteraction()
                onMoreClick()
            },
        )
    }
}

/**
 * 底栏：播放键 + 细轨道进度条 + 时间 + 全屏。
 *
 * 只有这一层订阅播放状态（200ms 一次的进度变化只让底栏重组，画面与顶栏不动）；
 * 拖动进度时用本地 `scrubbing` 跟手，松手才真的 seek，避免播放器被来回拽。
 */
@Composable
private fun PlaybackBottomBar(
    controller: PlaybackController,
    onToggleFullscreen: () -> Unit,
    onInteraction: () -> Unit,
    onSeekingChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val durationMs = state.durationMs.coerceAtLeast(0L)
    // 跟手分量按「总时长」归属：换一条流（时长变了）时旧的拖动值自动作废
    var scrubbing by remember(durationMs) { mutableStateOf<Float?>(null) }
    val played = if (durationMs > 0L) {
        (state.positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val progress = scrubbing ?: played
    val buffered = if (durationMs > 0L) {
        (state.bufferedPositionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val shownPositionMs = scrubbing
        ?.takeIf { durationMs > 0L }
        ?.let { (it * durationMs).toLong() }
        ?: state.positionMs

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(BottomScrim)
            // 两侧不再留内边距：按钮触控盒里已经自带一圈空白，省下来全给进度条
            .padding(
                top = Theme.spacing.xxl,
                bottom = Theme.spacing.xs,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OverlayIconButton(
            icon = if (state.isPlaying) IconSource.Pause else IconSource.PlayFilled,
            contentDescription = if (state.isPlaying) "暂停" else "播放",
            modifier = Modifier.padding(start = SideControlInset),
            hitWidth = SideControlHitWidth,
            onClick = {
                onInteraction()
                controller.togglePlayPause()
            },
        )
        PlaybackSeekBar(
            progress = progress,
            buffered = buffered,
            enabled = durationMs > 0L,
            onScrub = { fraction ->
                if (scrubbing == null) {
                    onInteraction()
                    onSeekingChanged(true)
                }
                scrubbing = fraction
            },
            onCommit = { fraction ->
                onInteraction()
                onSeekingChanged(false)
                scrubbing = null
                if (durationMs > 0L) controller.seekTo((fraction * durationMs).toLong())
            },
            // 也不加横向内边距：进度条吃满剩余宽度，只在两端留滑块自己的半径
            modifier = Modifier.weight(1f),
        )
        PlaybackTimeText(
            positionMs = shownPositionMs,
            durationMs = state.durationMs,
            // 收窄时间左侧留白（右侧由全屏按钮的 14dp 图标留白承担），宽度让给进度条
            modifier = Modifier.padding(start = Theme.spacing.xs),
        )
        OverlayIconButton(
            icon = IconSource.Fullscreen,
            contentDescription = "全屏",
            modifier = Modifier.padding(end = SideControlInset),
            hitWidth = SideControlHitWidth,
            onClick = {
                onInteraction()
                onToggleFullscreen()
            },
        )
    }
}

/**
 * 画面上的图标按钮：透明底 + 白色实心图标。
 *
 * 不复用 `core:component` 的 `IconButton`：那个是主题色淡底的圆形按钮（用在页面底色上），
 * 而这里的底色是视频，只能透明、图标只能固定白色 —— 是组件自己的规则。
 *
 * @param iconSize 图标档位：默认比页面图标收一档（[IconSize.Medium]），
 *   画面上的控件不宜抢视频本身；返回箭头本身字形窄小，由调用方显式放大
 */
@Composable
private fun OverlayIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: IconSize = IconSize.Medium,
    hitWidth: Dp = ControlTouchSize,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(width = hitWidth, height = ControlTouchSize)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        MikomiIcon(
            source = icon,
            contentDescription = contentDescription,
            tint = MediaContent,
            size = iconSize,
        )
    }
}

/** 时间：`当前位置 / 总时长`，等宽数字（秒数变化时文字宽度不跳）。 */
@Composable
private fun PlaybackTimeText(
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
 * 细轨道进度条：白色半透明轨道 + 主题色已播段 + 主题色圆滑块。
 *
 * 用 [Canvas] 自绘而不是 Material3 `Slider`：后者自带 48dp 高度、厚轨道与固定 thumb，
 * 压在视频画面上过重。点击定位与拖动跟手在同一个 `awaitEachGesture` 里完成，
 * 不拆两个 `pointerInput`（拆开会互相抢按下事件）。
 *
 * 回调走 `rememberUpdatedState`：`pointerInput(Unit)` 不随重组重启，闭包里必须读到最新的那个。
 */
@Composable
private fun PlaybackSeekBar(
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
private fun ResolvingIndicator(modifier: Modifier = Modifier) {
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
private fun formatTime(totalSeconds: Long): String {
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
