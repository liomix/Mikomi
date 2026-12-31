package com.liomix.mikomi.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.component.SideSheet
import com.liomix.mikomi.core.component.R as ComponentR
import com.liomix.mikomi.core.component.ImmersiveSystemBar
import com.liomix.mikomi.core.component.LandscapeOrientation
import com.liomix.mikomi.core.component.LocalToastState
import com.liomix.mikomi.core.component.rememberHaptic
import com.liomix.mikomi.core.componentpro.PlaybackSourceSheet
import com.liomix.mikomi.core.componentpro.danmaku.DanmakuSettingsSheet
import com.liomix.mikomi.core.media.player.PlayerScreenshot
import com.liomix.mikomi.core.media.player.VideoScale
import com.liomix.mikomi.core.model.video.CandidateOrigin
import com.liomix.mikomi.core.model.video.StreamCandidate
import com.liomix.mikomi.core.theme.HapticToken
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.feature.player.shared.PlayerEpisodeContent
import com.liomix.mikomi.feature.player.shared.PlayerFloatingBar
import com.liomix.mikomi.feature.player.shared.PlayerFloatingBarDefaults
import com.liomix.mikomi.feature.player.shared.PlayerTab
import com.liomix.mikomi.feature.player.shared.PlayerTabBar
import com.liomix.mikomi.feature.player.shared.PlayerWebView
import com.liomix.mikomi.feature.player.shared.VideoPlayback
import com.liomix.mikomi.feature.player.shared.scrollPercent
import kotlinx.coroutines.launch

/** 行内视频区宽高比：16:9，与 [VideoPlayback] 的行内舞台外框一致 */
private const val VIDEO_ASPECT_RATIO = 16f / 9f

/**
 * 播放页：行内形态为「视频区 + 标签栏 + 内容区」三段；全屏形态由同一个播放舞台铺满整屏。
 *
 * 播放舞台始终是根 `Box` 里的同一份 [VideoPlayback]（唯一一份 `PlayerSurface`）：
 * 行内时贴在顶部视频占位上方，全屏时改 `Modifier` 铺满整屏并切沉浸系统栏 —— 画面本体不重建，
 * 切全屏不黑一帧；页面内容（标签栏 / 选集）只作为舞台下面的占位，全屏时不再组合。
 *
 * 状态栏：行内白底黑字（页面最底层画白条）；全屏隐藏系统栏，滑出时用浅色图标。
 * 图标明暗由宿主按落点路由与全屏状态统一决定，页面只上报全屏事实（[onFullscreenChange]）。
 * 根 `Box` 最上层挂与详情页共用的 [PlaybackSourceSheet]（换源）与全屏选集抽屉。
 *
 * @param onFullscreenChange 全屏切换回调：宿主据此切换状态栏图标明暗（唯一决定者）
 */
@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onFullscreenChange: (Boolean) -> Unit = {},
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val toast = LocalToastState.current
    val context = LocalContext.current
    val haptic = rememberHaptic()
    var isFullscreen by rememberSaveable { mutableStateOf(false) }
    var videoScale by rememberSaveable { mutableStateOf(VideoScale.Fit) }
    var episodesSheetVisible by remember { mutableStateOf(false) }
    var danmakuSheetVisible by remember { mutableStateOf(false) }
    // 剧集网格的滚动状态提到页面层：悬浮「回到顶部」圆钮要读它的滚动百分比、并驱动它滚回顶部
    val episodeGridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val episodePercent by remember(episodeGridState) {
        derivedStateOf { episodeGridState.scrollPercent() }
    }
    // 悬浮圆钮的定位与让位高度，与详情页悬浮栏同一套：离底边 xxl。
    // 圆钮就是格里的按钮，滚动到最后一行的下方也要留出可滚过它的空间
    val floatingBottomMargin = Theme.spacing.xxl
    val floatingClearance = PlayerFloatingBarDefaults.ButtonSize + floatingBottomMargin + Theme.spacing.lg

    LaunchedEffect(state.playbackError) {
        state.playbackError?.let { message ->
            toast.show(message)
            viewModel.onPlaybackErrorShown()
        }
    }
    // 退出全屏时收掉只属于全屏的选集 / 弹幕设置抽屉；全屏状态上报宿主，状态栏图标明暗由宿主统一决定
    LaunchedEffect(isFullscreen) {
        if (!isFullscreen) {
            episodesSheetVisible = false
            danmakuSheetVisible = false
        }
        onFullscreenChange(isFullscreen)
    }

    ImmersiveSystemBar(enabled = isFullscreen)
    LandscapeOrientation(enabled = isFullscreen)
    BackHandler(enabled = isFullscreen) { isFullscreen = false }

    // 原生画面（SurfaceView）不跟随 Compose 的页面退场过渡：页面退场 / 切后台那一刻就把画面收起，
    // 否则返回详情页时视频会滞留在详情页上（表现为 VideoPlayback 还浮在详细页）。
    // 只在「进过 RESUMED 再掉下去」时收起：进入本页的进场动画期间保持可见，不闪一下黑。
    val lifecycleOwner = LocalLifecycleOwner.current
    var surfaceVisible by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val lifecycle = lifecycleOwner.lifecycle
        var wasResumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        val observer = LifecycleEventObserver { _, _ ->
            val resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (resumed) {
                wasResumed = true
                surfaceVisible = true
            } else if (wasResumed) {
                surfaceVisible = false
                // 退到后台 / 离开页面：立刻落盘并停声，不让视频在后台继续播
                viewModel.onLeaveForeground()
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            viewModel.onLeaveForeground()
        }
    }

    val selectedEpisode = state.episodes.firstOrNull { it.id == state.selectedEpisodeId }
    val episodeLine = buildString {
        append("第 ${state.currentEpisodeNumber} 集")
        val episodeTitle = selectedEpisode?.title?.takeIf { it.isNotBlank() }
        if (episodeTitle != null) append(" · ").append(episodeTitle)
    }
    val canPreviousEpisode = state.episodes.any { it.number == state.currentEpisodeNumber - 1 }
    val canNextEpisode = state.episodes.any { it.number == state.currentEpisodeNumber + 1 }
    // 全屏选集侧栏：按当前排序找当前集，打开时直接定位到它附近（上方留一行）
    val sortedEpisodes = remember(state.episodes, state.order) {
        if (state.order == EpisodeOrder.Ascending) {
            state.episodes.sortedBy { it.number }
        } else {
            state.episodes.sortedByDescending { it.number }
        }
    }
    val fullscreenGridStartIndex = remember(sortedEpisodes, state.selectedEpisodeId, state.currentEpisodeNumber) {
        val selectedIndex = sortedEpisodes.indexOfFirst { it.id == state.selectedEpisodeId }
            .takeIf { it >= 0 }
            ?: sortedEpisodes.indexOfFirst { it.number == state.currentEpisodeNumber }
        if (selectedIndex < 0) 0 else (selectedIndex - 3).coerceAtLeast(0)
    }
    // 每次打开都重建滚动状态：初始位置直接落在当前集，不先显示第 1 集再跳
    val fullscreenEpisodeGridState = key(isFullscreen && episodesSheetVisible) {
        rememberLazyGridState(initialFirstVisibleItemIndex = fullscreenGridStartIndex)
    }
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (!isFullscreen) {
            // 非沉浸：状态栏那一条固定白底（视频从它下方开始）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(statusBarTop)
                    .background(Color.White),
            )
            Column(modifier = Modifier.fillMaxSize()) {
                Spacer(Modifier.height(statusBarTop))
                // 视频区占位：舞台盖在它上面，这里撑出同样的高度把标签栏推下去
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(VIDEO_ASPECT_RATIO),
                )
                PlayerTabBar(
                    selectedTab = state.selectedTab,
                    onTabSelect = viewModel::onTabSelect,
                    danmakuSettings = state.danmakuSettings,
                    onDanmakuToggle = viewModel::onDanmakuToggle,
                    sourceName = state.sourceName,
                    lineName = state.lineName,
                    onSourceClick = viewModel::onSourceClick,
                    commentCount = state.commentCount,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    when (state.selectedTab) {
                        PlayerTab.Episodes -> PlayerEpisodeContent(
                            episodes = state.episodes,
                            isLoading = state.isEpisodesLoading,
                            selectedEpisodeId = state.selectedEpisodeId,
                            order = state.order,
                            onOrderToggle = viewModel::onOrderToggle,
                            onEpisodeClick = viewModel::onEpisodeClick,
                            gridState = episodeGridState,
                            bottomContentPadding = floatingClearance,
                            errorText = state.episodesError,
                            onRetry = viewModel::onRetryPrepare,
                            modifier = Modifier.fillMaxSize(),
                        )
                        PlayerTab.Comments -> Box(modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }

        // 播放舞台：唯一一份 PlayerSurface；全屏铺满整屏，行内恰好盖住顶部视频占位
        VideoPlayback(
            controller = viewModel.controller,
            animeTitle = state.animeTitle,
            episodeLine = episodeLine,
            isFullscreen = isFullscreen,
            scale = videoScale,
            danmakuTimeline = state.danmakuTimeline,
            danmakuSettings = state.danmakuSettings,
            canPreviousEpisode = canPreviousEpisode,
            canNextEpisode = canNextEpisode,
            onBack = if (isFullscreen) {
                { isFullscreen = false }
            } else {
                onBack
            },
            onMoreClick = {},
            onToggleFullscreen = { isFullscreen = !isFullscreen },
            onPreviousEpisode = viewModel::onPreviousEpisode,
            onNextEpisode = viewModel::onNextEpisode,
            onDanmakuToggle = viewModel::onDanmakuToggle,
            onDanmakuSettingsClick = { danmakuSheetVisible = true },
            onScreenshotClick = {
                scope.launch {
                    val saved = PlayerScreenshot.capture(context, viewModel.controller)
                    haptic(if (saved != null) HapticToken.Confirm else HapticToken.Reject)
                    toast.show(if (saved != null) "截图已保存" else "截图失败")
                }
            },
            // 全屏右上角设置：当前承载换源 / 换线路（复用同一个选择抽屉）
            onSettingsClick = viewModel::onSourceClick,
            onScaleChange = { videoScale = it },
            onEpisodesClick = { episodesSheetVisible = true },
            isResolving = state.phase.isResolving,
            resolvingText = state.phase.resolvingText ?: "正在解析...",
            resolvingAnimation = state.phase.resolvingAnimation ?: ComponentR.raw.loading_player_2,
            surfaceVisible = surfaceVisible,
            modifier = if (isFullscreen) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxWidth()
                    .padding(top = statusBarTop)
                    .aspectRatio(VIDEO_ASPECT_RATIO)
            },
            contentOverlay = {
                val phase = state.phase
                if (phase is PlayerPhase.Sniffing) {
                    key(phase.pageUrl, phase.userAgent) {
                        PlayerWebView(
                            pageUrl = phase.pageUrl,
                            userAgent = phase.userAgent,
                            isNetworkCandidate = viewModel::isNetworkCandidate,
                            onNetworkCandidate = { url, headers, cookie ->
                                viewModel.onWebCandidate(
                                    phase.pageUrl,
                                    StreamCandidate(
                                        url = url,
                                        headers = headers,
                                        cookie = cookie,
                                        origin = CandidateOrigin.Network,
                                    ),
                                )
                            },
                            onPageCandidate = { url, cookie ->
                                viewModel.onWebCandidate(
                                    phase.pageUrl,
                                    StreamCandidate(
                                        url = url,
                                        cookie = cookie,
                                        origin = CandidateOrigin.Page,
                                    ),
                                )
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            },
        )

        // 悬浮「回到顶部」圆钮：只在行内、当前是剧集列表、且已离开顶部时出现
        if (!isFullscreen) {
            PlayerFloatingBar(
                percent = if (state.selectedTab == PlayerTab.Episodes && !state.isEpisodesLoading) {
                    episodePercent
                } else {
                    0
                },
                onScrollToTop = {
                    scope.launch { episodeGridState.animateScrollToItem(0) }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                    .padding(
                        end = Theme.spacing.lg,
                        bottom = floatingBottomMargin,
                    ),
            )
        }

        // 全屏选集侧栏：复用剧集网格，从右侧滑出，选完留在全屏继续播
        SideSheet(
            visible = isFullscreen && episodesSheetVisible,
            onDismissRequest = { episodesSheetVisible = false },
            contentPadding = PaddingValues(top = Theme.spacing.sm, bottom = Theme.spacing.lg),
        ) {
            Text(
                text = "选集",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = Theme.spacing.lg),
            )
            PlayerEpisodeContent(
                episodes = state.episodes,
                isLoading = state.isEpisodesLoading,
                selectedEpisodeId = state.selectedEpisodeId,
                order = state.order,
                onOrderToggle = viewModel::onOrderToggle,
                onEpisodeClick = { episode ->
                    episodesSheetVisible = false
                    viewModel.onEpisodeClick(episode)
                },
                gridState = fullscreenEpisodeGridState,
                errorText = state.episodesError,
                onRetry = {
                    episodesSheetVisible = false
                    viewModel.onRetryPrepare()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        }

        // 弹幕设置侧栏：与设置页二级页共用同一份受控面板，改动实时回到播放器
        DanmakuSettingsSheet(
            visible = danmakuSheetVisible,
            settings = state.danmakuSettings,
            onSettingsChange = viewModel::onDanmakuSettingsChange,
            onDismissRequest = { danmakuSheetVisible = false },
        )

        PlaybackSourceSheet(
            state = state.playbackPicker,
            onDismissRequest = viewModel::onPickerDismiss,
            onSelectSource = viewModel::onPickerSelectSource,
            onSelectLine = viewModel::onPickerSelectLine,
            onConfirm = viewModel::onPickerConfirm,
            onRefresh = viewModel::onPickerRefresh,
        )
    }
}
