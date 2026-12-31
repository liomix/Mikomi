package com.liomix.mikomi.feature.profile.shared

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Container
import com.liomix.mikomi.core.component.EmptyState
import com.liomix.mikomi.core.component.IconButton
import com.liomix.mikomi.core.component.IconButtonStyle
import com.liomix.mikomi.core.component.LocalToastState
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.componentpro.DeleteDialog
import com.liomix.mikomi.core.componentpro.DeleteTarget
import com.liomix.mikomi.core.componentpro.shatter.ShatterHost
import com.liomix.mikomi.core.componentpro.rememberDeleteState
import com.liomix.mikomi.core.model.WatchHistory
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme

/** 观看历史的两种排序：最近观看在前（默认）/ 最早观看在前 */
private enum class HistorySort {
    RecentFirst,
    OldestFirst,
}

/** 整块内容区与空态容器同一个圆角 */
private val HistoryCardShape = RoundedCornerShape(20.dp)

/**
 * 个人页「历史」标签的内容区：整块圆角容器里依次是顶部条与观看记录行。
 *
 * - 顶部条：左排序（最近 / 最早观看在前，切换时用 Toast 提示当前顺序）、右 chevron 跳完整历史页；
 * - 列表：每部番剧一行（[WatchHistoryRow]），行与行之间只用 1dp 发丝线隔开；
 * - 空列表保持原来的空态。
 *
 * 数据由 ProfileViewModel 从 `ProfileWatchHistoryRepository` 订阅，点击行把整条记录交给导航层直接续播；
 * 长按行在指尖位置弹出错误态确认弹窗，确认后删除该条历史。
 *
 * @param items `null` 表示历史流尚未首次发射（仍在读库）：不渲染空态，避免进页 / 转场闪空态
 */
@Composable
internal fun HistoryContent(
    items: List<WatchHistory>?,
    onItemClick: (WatchHistory) -> Unit,
    onDeleteHistory: (animeId: String) -> Unit,
    onOpenHistory: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // 读数中：等真实历史到位，不闪「暂无历史」
    if (items == null) return
    val toast = LocalToastState.current
    val delete = rememberDeleteState()
    var sort by rememberSaveable { mutableStateOf(HistorySort.RecentFirst) }
    val ordered = remember(items, sort) {
        when (sort) {
            HistorySort.RecentFirst -> items.sortedByDescending { it.updatedAtEpochMs }
            HistorySort.OldestFirst -> items.sortedBy { it.updatedAtEpochMs }
        }
    }
    Box(modifier = modifier.fillMaxSize()) {
        Container(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            shape = HistoryCardShape,
            contentPadding = PaddingValues(0.dp),
        ) {
            // 尘粒交给宿主层统一画：盖在列表内容之上，又被容器圆角与页面顶栏压住
            ShatterHost(modifier = Modifier.fillMaxSize()) {
                if (items.isEmpty()) {
                    EmptyState(
                        text = "暂无历史",
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        HistoryHeader(
                            sort = sort,
                            onSortToggle = {
                                val next = when (sort) {
                                    HistorySort.RecentFirst -> HistorySort.OldestFirst
                                    HistorySort.OldestFirst -> HistorySort.RecentFirst
                                }
                                sort = next
                                toast.show(
                                    if (next == HistorySort.RecentFirst) "已切换为最近观看在前" else "已切换为最早观看在前",
                                )
                            },
                            onOpenHistory = onOpenHistory,
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        ) {
                            itemsIndexed(ordered, key = { _, item -> item.animeId }) { index, item ->
                                DeleteTarget(
                                    state = delete,
                                    id = item.animeId,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    WatchHistoryRow(
                                        item = item,
                                        onClick = { onItemClick(item) },
                                        onLongClick = { windowOffset ->
                                            delete.requestSingle(
                                                id = item.animeId,
                                                title = "你确定要删除「${item.animeTitle}」吗？",
                                                anchor = windowOffset,
                                                onDeleted = { onDeleteHistory(item.animeId) },
                                            )
                                        },
                                    )
                                }
                                if (index < ordered.lastIndex) {
                                    HorizontalDivider(
                                        thickness = Theme.dimension.hairline,
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                        modifier = Modifier.padding(start = Theme.spacing.md),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        DeleteDialog(state = delete)
    }
}

@Composable
private fun HistoryHeader(
    sort: HistorySort,
    onSortToggle: () -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sortRotation by animateFloatAsState(
        targetValue = if (sort == HistorySort.RecentFirst) 0f else 180f,
        label = "history-sort-rotation",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            contentDescription = if (sort == HistorySort.RecentFirst) "排序：最近观看在前" else "排序：最早观看在前",
            onClick = onSortToggle,
            style = IconButtonStyle.Plain,
        ) {
            MikomiIcon(
                source = IconSource.Sort,
                contentDescription = null,
                size = IconSize.Medium,
                modifier = Modifier.graphicsLayer { rotationZ = sortRotation },
            )
        }
        // 进入完整历史页（二级页）
        IconButton(
            contentDescription = "打开历史页",
            onClick = onOpenHistory,
            style = IconButtonStyle.Plain,
        ) {
            MikomiIcon(
                source = IconSource.Forward,
                contentDescription = null,
                size = IconSize.Medium,
            )
        }
    }
}
