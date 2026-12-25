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
import androidx.compose.foundation.layout.navigationBars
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
import com.liomix.mikomi.core.component.EnterStart
import com.liomix.mikomi.core.component.LocalToastState
import com.liomix.mikomi.core.component.rememberRegionEnter
import com.liomix.mikomi.core.componentpro.PlaybackSourceSheet
import com.liomix.mikomi.core.layout.BaseLayout
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.feature.detail.shared.DetailCommentContent
import com.liomix.mikomi.feature.detail.shared.DetailAniSummary
import com.liomix.mikomi.feature.detail.shared.DetailAniSummarySkeleton
import com.liomix.mikomi.feature.detail.shared.DetailTab
import com.liomix.mikomi.feature.detail.shared.CreditDetailDrawer
import com.liomix.mikomi.feature.detail.shared.DetailCreditsContent
import com.liomix.mikomi.feature.detail.shared.DetailFloatingBar
import com.liomix.mikomi.feature.detail.shared.DetailFloatingBarDefaults
import com.liomix.mikomi.feature.detail.shared.DetailTabBar
import com.liomix.mikomi.feature.detail.shared.DetailOverviewContent

/**
 * 详情页：自绘头部 + 标签栏 + 内容区。
 *
 * 走统一的 [BaseLayout] 滚动骨架（和其他页共享同一套过度滚动手感），
 * 只显式声明 `underStatusBar = true`：头部背景铺到状态栏后面，由 [DetailAniSummary] 自己按状态栏让位。
 * 加载时头部用同构骨架屏占位；概览、角色&主创、评论均已接入。
 * 右下角悬浮栏 [DetailFloatingBar] 承接收藏 / 播放入口，收藏反馈由页面级 [Toast] 提示。
 * 角色 / 主创卡片点击后由根 `Box` 上层的主创详情抽屉 [CreditDetailDrawer] 承接。
 * 评论标签自带列表滚动：切到评论时整页关掉外层滚动、把剩余高度交给评论区，避免同向嵌套滚动。
 */
@Composable
fun DetailScreen(
    onPlayEpisode: (
        animeId: String,
        episodeId: String,
        episodeNumber: Int,
        sourceId: String,
        lineName: String,
    ) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val anime = state.anime
    var selectedTab by rememberSaveable { mutableStateOf(DetailTab.Overview) }
    val toast = LocalToastState.current
    // 悬浮按钮组离底边的距离（比页边距再抬高一档，给手势条上方留出空间）
    val floatingBottomMargin = Theme.spacing.xxl
    // 页面内容为整组悬浮按钮让出的高度：按钮组 + 离底距离 + 一档呼吸
    val floatingClearance = DetailFloatingBarDefaults.TotalHeight + floatingBottomMargin + Theme.spacing.lg
    // 评论标签是自带滚动的 LazyColumn：外层底部留白会把它的视口截短一截，
    // 改为不占外层 padding，让列表铺到屏幕底部，让位交给列表自己的 contentPadding
    val isCommentsTab = selectedTab == DetailTab.Comments
    // 概览区入场时钟挂在页面这一层：切走标签时概览内容区会重建，时钟留在页面上才不会把「已播过」忘掉
    val overviewEnter = rememberRegionEnter(
        ready = anime != null,
        rhythm = Theme.motion.detailEnter,
        start = EnterStart.Immediately,
    )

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
            // 底部给悬浮按钮让出高度：滚到末尾时最后一项不被按钮盖住；评论列表例外，见上面注释
            contentPadding = PaddingValues(
                bottom = if (isCommentsTab) Theme.spacing.none else floatingClearance,
            ),
            verticalArrangement = Arrangement.Top,
            // 评论标签自己用 LazyColumn 滚动：此时关掉外层滚动，避免同向嵌套抢手势
            scrollable = selectedTab != DetailTab.Comments,
        ) {
            when {
                anime != null -> {
                    DetailAniSummary(
                        anime = anime,
                        isFactsLoading = state.isFactsLoading,
                    )
                    DetailTabBar(
                        selectedTab = selectedTab,
                        onSelect = { selectedTab = it },
                    ) {
                        when (selectedTab) {
                            DetailTab.Overview -> TabContentBox {
                                val overviewError = state.errorMessage
                                if (overviewError != null) {
                                    // 仅有入场预览（标题/封面）且基础数据拉取失败：头部保留，概览区给重试出口
                                    DetailErrorState(
                                        message = overviewError,
                                        onRetry = viewModel::refresh,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = Theme.spacing.xxl),
                                    )
                                } else {
                                    DetailOverviewContent(
                                        anime = anime,
                                        isLoading = state.isFactsLoading,
                                        enter = overviewEnter,
                                    )
                                }
                            }
                            DetailTab.Credits -> TabContentBox {
                                DetailCreditsContent(
                                    credits = state.credits,
                                    isLoading = state.isCreditsLoading,
                                    errorMessage = state.creditsError,
                                    onRetry = viewModel::retryCredits,
                                    onCreditClick = viewModel::openCreditDetail,
                                )
                            }
                            DetailTab.Comments -> DetailCommentContent(
                                state = state.comments,
                                onLoadMore = viewModel::loadMoreComments,
                                onRetry = viewModel::retryComments,
                                modifier = Modifier.fillMaxSize(),
                                // 让位放进列表内容底部：视口铺到底，最后一条仍能滚到悬浮按钮上方
                                bottomContentPadding = floatingClearance,
                            )
                        }
                    }
                }

                state.isLoading -> {
                    DetailAniSummarySkeleton()
                    DetailTabBar(
                        selectedTab = selectedTab,
                        onSelect = { selectedTab = it },
                    ) {}
                }

                else -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
                        .padding(top = Theme.spacing.xxl),
                    contentAlignment = Alignment.Center,
                ) {
                    DetailErrorState(
                        message = state.errorMessage,
                        onRetry = viewModel::refresh,
                    )
                }
            }
        }

        if (anime != null) {
            DetailFloatingBar(
                isFavorite = anime.isFavorite,
                onFavoriteChange = { favorite ->
                    viewModel.setFavorite(anime, favorite)
                    toast.show(if (favorite) "收藏成功" else "已取消收藏")
                },
                // 点播放：先弹底部抽屉选源 / 线路，确认后再进播放页
                onPlayClick = viewModel::openPlaybackPicker,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                    .padding(
                        end = Theme.spacing.lg,
                        bottom = floatingBottomMargin,
                    ),
            )
        }


        CreditDetailDrawer(
            state = state.creditDrawer,
            onDismissRequest = viewModel::dismissCreditDetail,
            onRetryDetail = viewModel::retryCreditDetail,
            onRetryComments = viewModel::retryCreditComments,
        )

        val picker = state.playbackPicker
        if (anime != null) {
            PlaybackSourceSheet(
                state = picker,
                episodeLabel = "第 ${state.episodes.firstOrNull()?.number ?: 1} 集",
                onDismissRequest = viewModel::dismissPlaybackPicker,
                onSelectSource = viewModel::selectPlaybackSource,
                onSelectLine = viewModel::selectPlaybackLine,
                onConfirm = {
                    val sourceId = picker.selectedSourceId
                    val lineName = picker.selectedLineName
                    if (sourceId != null && lineName != null) {
                        val episode = state.episodes.firstOrNull()
                        viewModel.dismissPlaybackPicker()
                        onPlayEpisode(
                            anime.id,
                            episode?.id.orEmpty(),
                            episode?.number ?: 1,
                            sourceId,
                            lineName,
                        )
                    }
                },
                onRetry = viewModel::retryPlaybackPicker,
            )
        }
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

/** 基础数据加载失败：结论 + 原因 + 重试按钮，整页与概览区共用同一套呈现 */
@Composable
private fun DetailErrorState(
    message: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EmptyState(
        title = "加载失败",
        description = message ?: "无法加载番剧信息",
        action = {
            Button(
                text = "重试",
                onClick = onRetry,
            )
        },
        modifier = modifier,
    )
}
