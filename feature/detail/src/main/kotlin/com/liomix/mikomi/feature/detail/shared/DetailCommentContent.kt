package com.liomix.mikomi.feature.detail.shared

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.liomix.mikomi.core.componentpro.CommentList
import com.liomix.mikomi.feature.detail.DetailCommentsUiState
import com.liomix.mikomi.core.theme.Theme

/**
 * 详情页「评论」标签的内容区：番剧短评列表，显示直接用 ③ 的 [CommentList]。
 *
 * 骨架、失败重试、空态与滚动到底的翻页占位都由组件承担；这里只把页面状态翻译成组件参数，
 * 不持有数据也不重复实现列表与时间格式。
 *
 * @param state 评论区加载状态
 * @param onLoadMore 滚动到底触发下一页
 * @param onRetry 首屏加载失败后的重试
 * @param bottomContentPadding 列表内容底部留白：详情页有右下角悬浮按钮，传入让位高度
 */
@Composable
internal fun DetailCommentContent(
    state: DetailCommentsUiState,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    bottomContentPadding: Dp = Theme.spacing.lg,
) {
    when (state) {
        DetailCommentsUiState.Idle,
        DetailCommentsUiState.Loading,
        -> CommentList(
            comments = emptyList(),
            modifier = modifier,
            isLoading = true,
        )

        is DetailCommentsUiState.Error -> CommentList(
            comments = emptyList(),
            modifier = modifier,
            errorMessage = state.message,
            onRetry = onRetry,
        )

        is DetailCommentsUiState.Loaded -> CommentList(
            comments = state.comments,
            modifier = modifier,
            hasMore = state.hasMore,
            appendFailed = state.appendFailed,
            onLoadMore = onLoadMore,
            bottomContentPadding = bottomContentPadding,
        )
    }
}
