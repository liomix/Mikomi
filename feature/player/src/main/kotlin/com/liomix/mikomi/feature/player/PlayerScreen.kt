package com.liomix.mikomi.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.component.BottomDrawer
import com.liomix.mikomi.core.component.ImmersiveSystemBars
import com.liomix.mikomi.core.component.LandscapeOrientation
import com.liomix.mikomi.core.component.LocalToastState
import com.liomix.mikomi.core.component.StatusBarIcons
import com.liomix.mikomi.core.componentpro.PlaybackSourceSheet
import com.liomix.mikomi.core.media.player.VideoScale
import com.liomix.mikomi.core.model.video.CandidateOrigin
import com.liomix.mikomi.core.model.video.StreamCandidate
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.feature.player.shared.PlayerEpisodeContent
import com.liomix.mikomi.feature.player.shared.PlayerTab
import com.liomix.mikomi.feature.player.shared.PlayerTabBar
import com.liomix.mikomi.feature.player.shared.PlayerWebView
import com.liomix.mikomi.feature.player.shared.VideoPlayback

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
 * 根 `Box` 最上层挂与详情页共用的 [PlaybackSourceSheet]（换源）与全屏选集抽屉。
 */
@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val toast = LocalToastState.current
    var isFullscreen by rememberSaveable { mutableStateOf(false) }
    var videoScale by rememberSaveable { mutableStateOf(VideoScale.Fit) }
    var episodesSheetVisible by remember { mutableStateOf(false) }

    LaunchedEffect(state.playbackError) {
        state.playbackError?.let { message ->
            toast.show(message)
            viewModel.onPlaybackErrorShown()
        }
    }
    // 退出全屏时收掉只属于全屏的选集抽屉
    LaunchedEffect(isFullscreen) {
        if (!isFullscreen) episodesSheetVisible = false
    }

    StatusBarIcons(dark = !isFullscreen)
    ImmersiveSystemBars(enabled = isFullscreen)
    LandscapeOrientation(enabled = isFullscreen)
    BackHandler(enabled = isFullscreen) { isFullscreen = false }

    val selectedEpisode = state.episodes.firstOrNull { it.id == state.selectedEpisodeId }
    val episodeSubtitle = buildString {
        append("第 ${state.currentEpisodeNumber} 集")
        val episodeTitle = selectedEpisode?.title?.takeIf { it.isNotBlank() }
        if (episodeTitle != null) append(" · ").append(episodeTitle)
    }
    val canPreviousEpisode = state.episodes.any { it.number == state.currentEpisodeNumber - 1 }
    val canNextEpisode = state.episodes.any { it.number == state.currentEpisodeNumber + 1 }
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
                    danmakuEnabled = state.danmakuEnabled,
                    onDanmakuToggle = viewModel::onDanmakuToggle,
                    sourceName = state.sourceName,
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
            title = state.title,
            episodeSubtitle = episodeSubtitle,
            isFullscreen = isFullscreen,
            scale = videoScale,
            danmakuEnabled = state.danmakuEnabled,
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
            onDanmakuSettingsClick = { toast.show("弹幕设置暂未开放") },
            onScreenshotClick = { toast.show("截屏暂未开放") },
            // 全屏右上角设置：当前承载换源 / 换线路（复用同一个选择抽屉）
            onSettingsClick = viewModel::onSourceClick,
            onToggleScale = {
                videoScale = if (videoScale == VideoScale.Fit) VideoScale.Crop else VideoScale.Fit
            },
            onEpisodesClick = { episodesSheetVisible = true },
            isResolving = state.phase is PlayerPhase.Resolving || state.phase is PlayerPhase.Starting,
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
                if (phase is PlayerPhase.Resolving) {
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

        // 全屏选集抽屉：复用剧集网格，选完留在全屏继续播
        BottomDrawer(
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
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        }

        PlaybackSourceSheet(
            state = state.playbackPicker,
            episodeLabel = "第 ${state.currentEpisodeNumber} 集",
            onDismissRequest = viewModel::onPickerDismiss,
            onSelectSource = viewModel::onPickerSelectSource,
            onSelectLine = viewModel::onPickerSelectLine,
            onConfirm = viewModel::onPickerConfirm,
            onRetry = viewModel::onPickerRetry,
        )
    }
}
