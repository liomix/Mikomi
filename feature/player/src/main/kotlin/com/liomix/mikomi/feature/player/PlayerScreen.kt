package com.liomix.mikomi.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.component.LocalToastState
import com.liomix.mikomi.core.componentpro.PlaybackSourceSheet
import com.liomix.mikomi.core.model.video.CandidateOrigin
import com.liomix.mikomi.core.model.video.StreamCandidate
import com.liomix.mikomi.feature.player.shared.PlayerEpisodeContent
import com.liomix.mikomi.feature.player.shared.PlayerTab
import com.liomix.mikomi.feature.player.shared.PlayerTabBar
import com.liomix.mikomi.feature.player.shared.PlayerWebView
import com.liomix.mikomi.feature.player.shared.VideoPlayback

/**
 * 播放页：自上而下三段——视频播放区、标签栏、内容区（占满剩余高度）。
 *
 * 视频区不沉浸（从状态栏下方开始），状态栏白底黑字由 [VideoPlayback] 自己处理。
 * 根 Box 最上层挂与详情页共用的 [PlaybackSourceSheet]：点源名胶囊换源。
 */
@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val toast = LocalToastState.current

    LaunchedEffect(state.playbackError) {
        state.playbackError?.let { message ->
            toast.show(message)
            viewModel.onPlaybackErrorShown()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            VideoPlayback(
                controller = viewModel.controller,
                title = state.title,
                onBack = onBack,
                onMoreClick = {},
                onToggleFullscreen = {},
                isResolving = state.phase is PlayerPhase.Resolving || state.phase is PlayerPhase.Starting,
                modifier = Modifier.fillMaxWidth(),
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
