package com.liomix.mikomi.feature.player.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.component.IconButton
import com.liomix.mikomi.core.component.IconButtonStyle
import com.liomix.mikomi.core.component.Loading
import com.liomix.mikomi.core.component.R as ComponentR
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.danmaku.timeline.DanmakuTimeline
import com.liomix.mikomi.core.media.player.PlaybackController
import com.liomix.mikomi.core.media.player.PlayerSurface
import com.liomix.mikomi.core.media.player.VideoScale
import com.liomix.mikomi.core.model.DanmakuSettings
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.feature.player.danmaku.PlaybackDanmaku
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * 播放舞台：画面本体 + 内容层 + 状态层 + 手势层 + 控件层 + 手势反馈层，行内与全屏共用同一份 [PlayerSurface]。
 *
 * 全屏切换只换舞台外框尺寸与控件层（[VideoPlaybackFull] / [InlinePlaybackOverlay]），
 * 画面本体在组合里始终是同一个节点 —— 不重建 Surface，切全屏不会黑一帧
 * （见 [PlayerSurface] 的注释）。
 *
 * 行内形态**不沉浸**：状态栏白底黑字与白色占位由页面负责，这里只画 16:9 画面；
 * 全屏形态铺满整屏（页面配沉浸系统栏）。
 *
 * 控件显隐、锁定态、手势反馈都收在本层：行内与全屏只负责按状态画各自版式，
 * 手势层统一在控件层之下（按钮优先收到点击），反馈层在控件层之上（不拦截触摸）。
 *
 * 画面与控制层都只认 [controller]：命令直接交给它，进度只订阅它的状态，
 * 页面不需要自己拿 ExoPlayer。
 *
 * @param controller 全应用唯一的播放器控制器
 * @param animeTitle 番名（顶栏第一行 / 全屏顶栏标题）
 * @param episodeLine 全屏顶栏第二行：`第 N 集 · 集标题`
 * @param isFullscreen 全屏形态：铺满舞台并交给 [VideoPlaybackFull] 画控件
 * @param scale 画面填充方式
 * @param danmakuTimeline 当前集弹幕时间轴
 * @param danmakuSettings 弹幕全局设置（开关、样式与屏蔽词）
 * @param canPreviousEpisode / @param canNextEpisode 全屏上一集 / 下一集是否可用
 * @param onBack 行内左上角返回
 * @param onMoreClick 行内右上角「更多」
 * @param onToggleFullscreen 行内全屏 / 全屏区「退出全屏」的切换
 * @param onPreviousEpisode / @param onNextEpisode 全屏上一集 / 下一集
 * @param onDanmakuToggle 全屏弹幕开关
 * @param onDanmakuSettingsClick 全屏弹幕设置
 * @param onScreenshotClick 全屏截屏
 * @param onSettingsClick 全屏右上角设置
 * @param onScaleChange 全屏填充方式切换
 * @param onEpisodesClick 全屏选集
 * @param isResolving 正在解析播放地址：画面区进入黑底状态层并显示「正在解析...」
 * @param surfaceVisible 画面本体是否可见：页面退场 / 切后台时由页面置 false，把原生 Surface 立刻收起
 * @param contentOverlay 画面内容层插槽：压在视频画面上、但在状态与控件之下（隐藏 WebView 等）
 */
@Composable
fun VideoPlayback(
    controller: PlaybackController,
    animeTitle: String,
    episodeLine: String,
    isFullscreen: Boolean,
    scale: VideoScale,
    danmakuTimeline: DanmakuTimeline,
    danmakuSettings: DanmakuSettings,
    canPreviousEpisode: Boolean,
    canNextEpisode: Boolean,
    onBack: () -> Unit,
    onMoreClick: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onPreviousEpisode: () -> Unit,
    onNextEpisode: () -> Unit,
    onDanmakuToggle: () -> Unit,
    onDanmakuSettingsClick: () -> Unit,
    onScreenshotClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onScaleChange: (VideoScale) -> Unit,
    onEpisodesClick: () -> Unit,
    isResolving: Boolean = false,
    resolvingText: String = "正在解析...",
    resolvingAnimation: Int = ComponentR.raw.loading_player_2,
    surfaceVisible: Boolean = true,
    modifier: Modifier = Modifier,
    contentOverlay: @Composable BoxScope.() -> Unit = {},
) {
    // 状态层只关心缓冲翻转，不订阅 200ms 的进度变化
    val activity by remember(controller) {
        controller.state
            .map { PlaybackActivity(isPlaying = it.isPlaying, isBuffering = it.isBuffering) }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = PlaybackActivity(false, false))

    val gestureState = remember { PlayerGestureState() }
    var locked by rememberSaveable { mutableStateOf(false) }
    var unlockHintVisible by remember { mutableStateOf(false) }
    var unlockHintTick by remember { mutableIntStateOf(0) }
    val controls = rememberPlaybackOverlayState(controller, isResolving, locked)

    // 退出全屏时清掉只属于全屏的锁定态
    LaunchedEffect(isFullscreen) {
        if (!isFullscreen) {
            locked = false
            unlockHintVisible = false
            gestureState.zoomScale = 1f
            gestureState.zoomOffset = Offset.Zero
        }
    }
    // 锁定后点画面露出的解锁胶囊：几秒无操作自动收起
    LaunchedEffect(unlockHintVisible, unlockHintTick) {
        if (unlockHintVisible) {
            delay(ControlsAutoHideMillis)
            unlockHintVisible = false
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .clipToBounds(),
    ) {
        // 1. 画面本体：始终是同一个 AndroidView，全屏只是舞台外框变大；双指缩放只作用于画面层
        PlayerSurface(
            controller = controller,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = gestureState.zoomScale
                    scaleY = gestureState.zoomScale
                    translationX = gestureState.zoomOffset.x
                    translationY = gestureState.zoomOffset.y
                },
            scale = scale,
            visible = surfaceVisible,
        )
        // 2. 内容层：外部运行内容（隐藏 WebView），在画面之上、状态与控件之下
        contentOverlay()
        // 3. 弹幕层：压在画面之上、状态与手势控件之下，纯绘制不拦截触摸
        PlaybackDanmaku(
            controller = controller,
            timeline = danmakuTimeline,
            settings = danmakuSettings,
            modifier = Modifier.fillMaxSize(),
        )
        // 4. 状态层：查找 / 解析时黑底阶段动画与文案；否则仅缓冲时出「正在缓冲...」
        if (isResolving) {
            ResolvingIndicator(
                text = resolvingText,
                animationRes = resolvingAnimation,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (activity.isBuffering) {
            Loading(
                modifier = Modifier.align(Alignment.Center),
                animationRes = ComponentR.raw.loading_player_3,
                size = PlayerLoadingSize,
                text = "正在缓冲...",
                textColor = MaterialTheme.colorScheme.primary,
            )
        }
        // 5. 手势层：透明铺满，位于控件之下；解析中禁用
        PlayerGestureLayer(
            controller = controller,
            state = gestureState,
            enabled = !isResolving,
            locked = isFullscreen && locked,
            onTap = controls::toggle,
            onDoubleTapPlayPause = {
                // 双击暂停只切状态，不呼出控件浮层
                if (controller.state.value.isPlaying) controls.suppressNextPauseReveal()
                controller.togglePlayPause()
            },
            onUnlockHint = {
                unlockHintVisible = true
                unlockHintTick++
            },
            modifier = Modifier.matchParentSize(),
        )
        // 6. 控件层：行内（返回 / 标题 / 更多 + 进度条底栏）或全屏（VideoPlaybackFull）
        if (isFullscreen) {
            VideoPlaybackFull(
                controller = controller,
                controls = controls,
                locked = locked,
                onLockedChange = { locked = it },
                unlockHintVisible = unlockHintVisible,
                onUnlockHintVisibleChange = { unlockHintVisible = it },
                animeTitle = animeTitle,
                episodeLine = episodeLine,
                scale = scale,
                danmakuSettings = danmakuSettings,
                isResolving = isResolving,
                canPreviousEpisode = canPreviousEpisode,
                canNextEpisode = canNextEpisode,
                onBack = onBack,
                onSettingsClick = onSettingsClick,
                onScreenshotClick = onScreenshotClick,
                onPreviousEpisode = onPreviousEpisode,
                onNextEpisode = onNextEpisode,
                onDanmakuToggle = onDanmakuToggle,
                onDanmakuSettingsClick = onDanmakuSettingsClick,
                onScaleChange = onScaleChange,
                onEpisodesClick = onEpisodesClick,
                onExitFullscreen = onToggleFullscreen,
            )
        } else {
            InlinePlaybackOverlay(
                controller = controller,
                controls = controls,
                animeTitle = animeTitle,
                isResolving = isResolving,
                onBack = onBack,
                onMoreClick = onMoreClick,
                onToggleFullscreen = onToggleFullscreen,
            )
        }
        // 7. 暂停常驻：居中播放三角属于控件层，独立于顶 / 底栏显隐，点击恢复播放
        val paused = !isResolving && !activity.isPlaying && !activity.isBuffering &&
            !(isFullscreen && locked)
        if (paused) {
            PausedPlayButton(
                onClick = { controller.togglePlayPause() },
                modifier = Modifier.align(Alignment.Center),
            )
        }
        // 8. 手势反馈层：倍速 / 亮度音量 / seek 预览，不拦截触摸
        PlayerGestureFeedback(
            state = gestureState,
            fullPreview = isFullscreen,
            modifier = Modifier.matchParentSize(),
        )
    }
}

/** 暂停态常驻的居中播放按钮：裸图标，白色模拟毛玻璃观感 */
@Composable
private fun PausedPlayButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        contentDescription = "播放",
        onClick = onClick,
        modifier = modifier,
        style = IconButtonStyle.Plain,
        size = 88.dp,
    ) {
        MikomiIcon(
            source = IconSource.PlayFilled,
            contentDescription = null,
            size = IconSize(56.dp),
            tint = Color.White.copy(alpha = 0.86f),
        )
    }
}

/** 行内控件层：顶栏（返回 / 标题 / 更多）+ 底栏（播放 / 进度 / 时间 / 全屏） */
@Composable
private fun BoxScope.InlinePlaybackOverlay(
    controller: PlaybackController,
    controls: PlaybackOverlayState,
    animeTitle: String,
    isResolving: Boolean,
    onBack: () -> Unit,
    onMoreClick: () -> Unit,
    onToggleFullscreen: () -> Unit,
) {
    ControlsVisibility(
        visible = controls.visible,
        modifier = Modifier.align(Alignment.TopCenter),
    ) {
        InlineTopBar(
            animeTitle = animeTitle,
            onBack = onBack,
            onMoreClick = onMoreClick,
            onInteraction = controls::onInteraction,
        )
    }
    ControlsVisibility(
        visible = controls.visible && !isResolving,
        modifier = Modifier.align(Alignment.BottomCenter),
    ) {
        InlineBottomBar(
            controller = controller,
            onToggleFullscreen = onToggleFullscreen,
            onInteraction = controls::onInteraction,
            onSeekingChanged = controls::onSeekingChanged,
        )
    }
}

/** 行内顶栏：返回（无箭尾的单折角）+ 左对齐标题 + 更多。 */
@Composable
private fun InlineTopBar(
    animeTitle: String,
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
                // 上边也不留：顶栏图标贴画面顶缘（按钮盒里图标自带 14dp 内缩）
                top = Theme.spacing.none,
                // 下边留得比上边大：渐隐有地方淡出去，标题也不会贴着渐隐的边
                bottom = Theme.spacing.xxl,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OverlayIconButton(
            icon = IconSource.Back,
            contentDescription = "返回",
            modifier = Modifier.padding(start = SideControlInset),
            hitWidth = SideControlHitWidth,
            onClick = {
                onInteraction()
                onBack()
            },
        )
        // 标题左缘从 40dp 起，与底栏进度条轨道左端对齐（返回按钮触控区收窄省掉了左侧留白）
        Text(
            text = animeTitle,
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
 * 行内底栏：播放键 + 细轨道进度条 + 时间 + 全屏。
 *
 * 只有这一层订阅播放状态（200ms 一次的进度变化只让底栏重组，画面与顶栏不动）；
 * 拖动进度条时上方浮出紧凑时间胶囊，松手才真的 seek，避免播放器被来回拽。
 */
@Composable
private fun InlineBottomBar(
    controller: PlaybackController,
    onToggleFullscreen: () -> Unit,
    onInteraction: () -> Unit,
    onSeekingChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val durationMs = state.durationMs.coerceAtLeast(0L)
    val scrubState = rememberPlaybackScrubState(durationMs, onSeekingChanged)
    val played = if (durationMs > 0L) {
        (state.positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val buffered = if (durationMs > 0L) {
        (state.bufferedPositionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val shownPositionMs = scrubState.fraction
        ?.takeIf { durationMs > 0L }
        ?.let { (it * durationMs).toLong() }
        ?: state.positionMs
    // 松手后保留最后一帧时间，让预览胶囊的退场动画不闪空
    var lastPreviewMs by remember { mutableStateOf<Long?>(null) }
    SideEffect { if (scrubState.isScrubbing) lastPreviewMs = shownPositionMs }
    val previewMs = if (scrubState.isScrubbing) shownPositionMs else lastPreviewMs

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (previewMs != null) {
            SeekPreviewPopup(
                targetMs = previewMs,
                durationMs = state.durationMs,
                compact = true,
                visible = scrubState.isScrubbing,
                modifier = Modifier.padding(bottom = Theme.spacing.xs),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(BottomScrim)
                // 两侧不再留内边距：按钮触控盒里已经自带一圈空白，省下来全给进度条
                .padding(
                    top = Theme.spacing.xxl,
                    // 底边不留：底栏图标贴画面底缘（图标在按钮盒里自带 14dp 内缩）
                    bottom = Theme.spacing.none,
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
                played = played,
                buffered = buffered,
                scrubState = scrubState,
                enabled = durationMs > 0L,
                onInteraction = onInteraction,
                onSeekingChanged = onSeekingChanged,
                onSeek = { fraction -> if (durationMs > 0L) controller.seekTo((fraction * durationMs).toLong()) },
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
}
