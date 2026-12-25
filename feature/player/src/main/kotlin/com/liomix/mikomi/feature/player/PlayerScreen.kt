package com.liomix.mikomi.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.feature.player.shared.PlayerEpisodeContent
import com.liomix.mikomi.feature.player.shared.PlayerTab
import com.liomix.mikomi.feature.player.shared.PlayerTabBar
import com.liomix.mikomi.feature.player.shared.VideoPlayback

/**
 * 播放页：自上而下三段——视频播放区、标签栏、内容区（占满剩余高度）。
 *
 * 视频区不沉浸（从状态栏下方开始），状态栏白底黑字由 [VideoPlayback] 自己处理。
 * 内容区按当前标签分流：「剧集」下是 [PlayerEpisodeContent]；「评论」的内容组件还没实现，先留白。
 */
@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        VideoPlayback(
            controller = viewModel.controller,
            title = state.title,
            onBack = onBack,
            // 更多 / 全屏 动作还没接：先占位
            onMoreClick = {},
            onToggleFullscreen = {},
            modifier = Modifier.fillMaxWidth(),
        )
        PlayerTabBar(
            selectedTab = state.selectedTab,
            onTabSelect = viewModel::onTabSelect,
            danmakuEnabled = state.danmakuEnabled,
            onDanmakuToggle = viewModel::onDanmakuToggle,
            sourceName = state.sourceName,
            // 换源动作等出流层接入后再接
            onSourceClick = {},
            commentCount = state.commentCount,
        )
        // 内容区：按标签分流，占满剩余高度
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
                // 评论内容组件还没实现，先留白
                PlayerTab.Comments -> Box(modifier = Modifier.fillMaxSize())
            }
        }
    }
}
