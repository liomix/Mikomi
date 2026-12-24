package com.liomix.mikomi.feature.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.component.Button
import com.liomix.mikomi.core.component.EmptyState
import com.liomix.mikomi.core.layout.BaseLayout
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.feature.detail.shared.AniCommentContent
import com.liomix.mikomi.feature.detail.shared.AniSummary
import com.liomix.mikomi.feature.detail.shared.AniSummarySkeleton
import com.liomix.mikomi.feature.detail.shared.DetailTab
import com.liomix.mikomi.feature.detail.shared.CreditDetailDrawer
import com.liomix.mikomi.feature.detail.shared.CreditsContent
import com.liomix.mikomi.feature.detail.shared.DetailTabBar
import com.liomix.mikomi.feature.detail.shared.OverviewContent

/**
 * 详情页：自绘头部 + 标签栏 + 内容区。
 *
 * 走统一的 [BaseLayout] 滚动骨架（和其他页共享同一套过度滚动手感），
 * 只显式声明 `underStatusBar = true`：头部背景铺到状态栏后面，由 [AniSummary] 自己按状态栏让位。
 * 加载时头部用同构骨架屏占位；概览、角色&主创、评论均已接入，右侧悬浮按钮待接入。
 * 角色 / 主创卡片点击后由根 `Box` 上层的主创详情抽屉 [CreditDetailDrawer] 承接。
 * 评论标签自带列表滚动：切到评论时整页关掉外层滚动、把剩余高度交给评论区，避免同向嵌套滚动。
 */
@Composable
fun DetailScreen(
    onBack: () -> Unit,
    onPlayEpisode: (animeId: String, episodeId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val anime = state.anime
    var selectedTab by rememberSaveable { mutableStateOf(DetailTab.Overview) }

    // 标签页懒加载：首次切到对应标签才发请求
    LaunchedEffect(selectedTab) {
        when (selectedTab) {
            DetailTab.Credits -> viewModel.loadCredits()
            DetailTab.Comments -> viewModel.loadComments()
            DetailTab.Overview -> Unit
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        BaseLayout(
            modifier = Modifier.fillMaxSize(),
            underStatusBar = true,
            contentPadding = PaddingValues(bottom = Theme.spacing.xl),
            verticalArrangement = Arrangement.Top,
            // 评论标签自己用 LazyColumn 滚动：此时关掉外层滚动，避免同向嵌套抢手势
            scrollable = selectedTab != DetailTab.Comments,
        ) {
            when {
                anime != null -> {
                    AniSummary(
                        anime = anime,
                        isFactsLoading = state.isFactsLoading,
                    )
                    DetailTabBar(
                        selectedTab = selectedTab,
                        onSelect = { selectedTab = it },
                    )
                    when (selectedTab) {
                        DetailTab.Overview -> TabContentBox {
                            OverviewContent(
                                anime = anime,
                                isLoading = state.isFactsLoading,
                            )
                        }
                        DetailTab.Credits -> TabContentBox {
                            CreditsContent(
                                credits = state.credits,
                                isLoading = state.isCreditsLoading,
                                errorMessage = state.creditsError,
                                onRetry = viewModel::retryCredits,
                                onCreditClick = viewModel::openCreditDetail,
                            )
                        }
                        DetailTab.Comments -> AniCommentContent(
                            state = state.comments,
                            onLoadMore = viewModel::loadMoreComments,
                            onRetry = viewModel::retryComments,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                    }
                }

                state.isLoading -> {
                    AniSummarySkeleton()
                    DetailTabBar(
                        selectedTab = selectedTab,
                        onSelect = { selectedTab = it },
                    )
                }

                else -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
                        .padding(top = Theme.spacing.xxl),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        title = "加载失败",
                        description = state.errorMessage ?: "无法加载番剧信息",
                        action = {
                            Button(
                                text = "重试",
                                onClick = viewModel::refresh,
                            )
                        },
                    )
                }
            }
        }

        CreditDetailDrawer(
            state = state.creditDrawer,
            onDismissRequest = viewModel::dismissCreditDetail,
            onRetryDetail = viewModel::retryCreditDetail,
            onRetryComments = viewModel::retryCreditComments,
        )
    }
}

/** 概览 / 角色&主创 两页的内容边距：左右页面槽 + 顶部与标签栏拉开一档 */
@Composable
private fun TabContentBox(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = Theme.spacing.lg,
                end = Theme.spacing.lg,
                top = Theme.spacing.lg,
            ),
    ) {
        content()
    }
}
