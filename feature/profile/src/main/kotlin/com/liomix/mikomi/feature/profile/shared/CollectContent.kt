package com.liomix.mikomi.feature.profile.shared

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.AlertDialog
import com.liomix.mikomi.core.component.AlertType
import com.liomix.mikomi.core.component.Container
import com.liomix.mikomi.core.component.EmptyState
import com.liomix.mikomi.core.component.IconButton
import com.liomix.mikomi.core.component.IconButtonStyle
import com.liomix.mikomi.core.component.LocalToastState
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.component.rememberHaptic
import com.liomix.mikomi.core.componentpro.AnimeCard
import com.liomix.mikomi.core.layout.GridLayout
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.AnimePreview
import com.liomix.mikomi.core.model.toPreview
import com.liomix.mikomi.core.theme.HapticToken
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme

/** 收藏的两种排序：最近收藏在前（默认）/ 最早收藏在前 */
private enum class CollectSort {
    RecentFirst,
    OldestFirst,
}

/** 整块内容区与空态容器同一个圆角 */
private val CollectCardShape = RoundedCornerShape(20.dp)

/** 收藏区网格列数：固定三列，与顶部条两侧按钮的动静形成紧凑的卡片预览 */
private const val CollectPreviewColumns = 3

/**
 * 个人页「收藏」标签的内容区：整块圆角容器里是顶部条与三列海报网格。
 *
 * - 顶部条：左排序（最近 / 最早收藏在前，切换时用 Toast 提示当前顺序）、右 chevron 跳完整收藏页；
 * - 网格：三列 [AnimeCard]，在卡片内独立滚动；数据顺序由 `CollectRepository` 保证（最近收藏在前），
 *   切到「最早收藏在前」时直接倒序，不在界面重复按时间戳排序；
 * - 空列表保持原来的空态。
 *
 * 数据由 ProfileViewModel 从 `CollectRepository` 订阅；点卡片把 [AnimePreview] 交给页面回传导航层进详情，
 * 长按卡片在指尖位置弹错误态确认框，确认后取消该条收藏。
 *
 * @param items `null` 表示收藏流尚未首次发射（仍在读库）：不渲染空态也不渲染占位，避免进页 / 转场闪空态；
 *   只有确实拿到空列表时才展示「暂无收藏」
 */
@Composable
internal fun CollectContent(
    items: List<Anime>?,
    onAnimeClick: (AnimePreview) -> Unit,
    onRemoveCollected: (animeId: String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenCollections: () -> Unit = {},
) {
    // 读数中：不画任何内容，等真实收藏到位（共享元素也能直接落到卡片上）
    if (items == null) return
    val toast = LocalToastState.current
    val haptic = rememberHaptic()
    var sort by rememberSaveable { mutableStateOf(CollectSort.RecentFirst) }
    var removeTarget by remember { mutableStateOf<Anime?>(null) }
    var removeVisible by remember { mutableStateOf(false) }
    var removeAnchor by remember { mutableStateOf(Offset.Unspecified) }
    val ordered = remember(items, sort) {
        when (sort) {
            CollectSort.RecentFirst -> items
            CollectSort.OldestFirst -> items.asReversed()
        }
    }
    Container(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        shape = CollectCardShape,
        contentPadding = PaddingValues(0.dp),
    ) {
        if (items.isEmpty()) {
            EmptyState(
                text = "暂无收藏",
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                CollectHeader(
                    sort = sort,
                    onSortToggle = {
                        val next = when (sort) {
                            CollectSort.RecentFirst -> CollectSort.OldestFirst
                            CollectSort.OldestFirst -> CollectSort.RecentFirst
                        }
                        sort = next
                        toast.show(
                            if (next == CollectSort.RecentFirst) "已切换为最近收藏在前" else "已切换为最早收藏在前",
                        )
                    },
                    onOpenCollections = onOpenCollections,
                )
                GridLayout(
                    columns = GridCells.Fixed(CollectPreviewColumns),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        // 共享元素在页内层级做形变时由网格视口裁剪：封面只会在头部下方滑动归位，不会盖到头部上
                        .clipToBounds(),
                    contentPadding = PaddingValues(
                        start = Theme.spacing.lg,
                        end = Theme.spacing.lg,
                        top = Theme.spacing.xs,
                        bottom = Theme.spacing.md,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(Theme.spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Theme.spacing.md),
                ) {
                    items(ordered, key = { it.id }) { anime ->
                        AnimeCard(
                            anime = anime,
                            onClick = { onAnimeClick(anime.toPreview()) },
                            onLongClick = { windowOffset ->
                                haptic(HapticToken.LongPress)
                                removeTarget = anime
                                removeAnchor = windowOffset
                                removeVisible = true
                            },
                        )
                    }
                }
            }
        }
    }

    removeTarget?.let { target ->
        AlertDialog(
            visible = removeVisible,
            type = AlertType.Error,
            title = "确定取消收藏「${target.title}」吗？",
            anchor = removeAnchor,
            onDismissRequest = { removeVisible = false },
            confirmText = "取消收藏",
            onConfirm = {
                removeVisible = false
                onRemoveCollected(target.id)
                toast.show("已取消收藏「${target.title}」")
            },
            dismissText = "取消",
            onDismissAction = { removeVisible = false },
        )
    }
}

@Composable
private fun CollectHeader(
    sort: CollectSort,
    onSortToggle: () -> Unit,
    onOpenCollections: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sortRotation by animateFloatAsState(
        targetValue = if (sort == CollectSort.RecentFirst) 0f else 180f,
        label = "collect-sort-rotation",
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
            contentDescription = if (sort == CollectSort.RecentFirst) "排序：最近收藏在前" else "排序：最早收藏在前",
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
        // 进入完整收藏页（二级页）
        IconButton(
            contentDescription = "打开收藏页",
            onClick = onOpenCollections,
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
