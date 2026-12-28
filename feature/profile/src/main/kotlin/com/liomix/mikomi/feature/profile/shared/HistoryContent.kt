package com.liomix.mikomi.feature.profile.shared

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liomix.mikomi.core.component.AlertDialog
import com.liomix.mikomi.core.component.AlertType
import com.liomix.mikomi.core.component.Container
import com.liomix.mikomi.core.component.EmptyState
import com.liomix.mikomi.core.component.IconButton
import com.liomix.mikomi.core.component.IconButtonStyle
import com.liomix.mikomi.core.component.Image
import com.liomix.mikomi.core.component.LocalToastState
import com.liomix.mikomi.core.component.rememberHaptic
import com.liomix.mikomi.core.component.Tag
import com.liomix.mikomi.core.component.TextScrolling
import com.liomix.mikomi.core.component.TagStyle
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.model.WatchHistory
import com.liomix.mikomi.core.theme.HapticToken
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 观看历史的两种排序：最近观看在前（默认）/ 最早观看在前 */
private enum class HistorySort {
    RecentFirst,
    OldestFirst,
}

/** 封面缩略图宽：140dp 下 16:9 高约 79dp，横版画面叠时长角标 */
private val HistoryCoverWidth = 140.dp

/** 整块内容区与空态容器同一个圆角 */
private val HistoryCardShape = RoundedCornerShape(20.dp)

/** 横版封面裁切重心：横向居中、纵向略微上移（-1 贴顶、0 居中、1 贴底） */
private val HistoryCoverAlignment = BiasAlignment(horizontalBias = 0f, verticalBias = -0.25f)

/**
 * 个人页「历史」标签的内容区：整块圆角容器里依次是顶部条与观看记录行。
 *
 * - 顶部条：左排序（最近 / 最早观看在前，切换时用 Toast 提示当前顺序）、右 chevron（留给以后跳历史页）；
 * - 列表：每部番剧一行，左侧 16:9 横版封面并在右下角叠 [TagStyle.Glass] 进度角标，
 *   右侧标题、视频源、观看日期；行与行之间只用 1dp 发丝线隔开；
 * - 空列表保持原来的空态。
 *
 * 数据由 ProfileViewModel 从 `WatchHistoryRepository` 订阅，点击行把整条记录交给导航层直接续播；
 * 长按行在指尖位置弹出错误态确认弹窗，确认后删除该条历史。
 */
@Composable
internal fun HistoryContent(
    items: List<WatchHistory>,
    onItemClick: (WatchHistory) -> Unit,
    onDeleteHistory: (animeId: String) -> Unit,
    onOpenHistory: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val toast = LocalToastState.current
    val haptic = rememberHaptic()
    var sort by rememberSaveable { mutableStateOf(HistorySort.RecentFirst) }
    // 删除确认弹窗：目标保留到下次长按，退场动画期间标题不能先空掉
    var deleteTarget by remember { mutableStateOf<WatchHistory?>(null) }
    var deleteVisible by remember { mutableStateOf(false) }
    var deleteAnchor by remember { mutableStateOf(Offset.Unspecified) }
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
                            HistoryRow(
                                item = item,
                                onClick = { onItemClick(item) },
                                onLongClick = { windowOffset ->
                                    haptic(HapticToken.LongPress)
                                    deleteTarget = item
                                    deleteAnchor = windowOffset
                                    deleteVisible = true
                                },
                            )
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
        deleteTarget?.let { target ->
            AlertDialog(
                visible = deleteVisible,
                type = AlertType.Error,
                title = "你确定要删除「${target.animeTitle}」吗？",
                anchor = deleteAnchor,
                onDismissRequest = { deleteVisible = false },
                confirmText = "删除",
                onConfirm = {
                    deleteVisible = false
                    onDeleteHistory(target.animeId)
                },
                dismissText = "取消",
                onDismissAction = { deleteVisible = false },
            )
        }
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
        // 留给以后的历史页入口：现在只占位响应点击，不带折叠语义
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

@Composable
private fun HistoryRow(
    item: WatchHistory,
    onClick: () -> Unit,
    onLongClick: (windowOffset: Offset) -> Unit,
    modifier: Modifier = Modifier,
) {
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val interactionSource = remember { MutableInteractionSource() }
    val indication = LocalIndication.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coordinates = it }
            // 不用 clickable 是因为要拿长按落点；水波纹用同一套 PressInteraction 自己驱动，
            // 保留与 clickable 一致的点按 / 长按反馈（容器已按圆角裁剪，波纹自然收在卡片里）
            .indication(interactionSource = interactionSource, indication = indication)
            .pointerInput(item.animeId, interactionSource) {
                detectTapGestures(
                    onPress = { pressOffset ->
                        val press = PressInteraction.Press(pressOffset)
                        interactionSource.emit(press)
                        val released = tryAwaitRelease()
                        interactionSource.emit(
                            if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press),
                        )
                    },
                    onTap = { onClick() },
                    onLongPress = { local ->
                        // 本地坐标换算成窗口坐标，交给弹窗做「跟手」定位
                        onLongClick(coordinates?.localToWindow(local) ?: local)
                    },
                )
            }
            .padding(horizontal = Theme.spacing.md, vertical = Theme.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.md),
    ) {
        HistoryCover(item = item)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.xs),
        ) {
            TextScrolling(
                text = item.animeTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            )
            HistoryMetaRow(
                icon = IconSource.Cloud,
                text = remember(item.sourceName, item.lineName) {
                    // 线路名「线路1」只留编号，展示成「7sefun-1」这种紧凑写法
                    listOf(item.sourceName, item.lineName.removePrefix("线路").trim())
                        .filter { it.isNotBlank() }
                        .joinToString("-")
                        .ifBlank { "未知视频源" }
                },
            )
            HistoryMetaRow(
                icon = IconSource.DeviceMobile,
                text = remember(item.updatedAtEpochMs) { formatWatchedDate(item.updatedAtEpochMs) },
            )
        }
    }
}

/** 左侧 16:9 横版封面：右下角叠模拟毛玻璃进度角标（黑底白字，压在封面上不随主题翻转） */
@Composable
private fun HistoryCover(item: WatchHistory, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(HistoryCoverWidth)
            .aspectRatio(16f / 9f)
            .clip(MaterialTheme.shapes.small),
    ) {
        Image(
            model = item.coverUrl,
            contentDescription = null,
            // 竖版封面裁进 16:9 横版时取景中心上移，优先保留人物头部区域
            alignment = HistoryCoverAlignment,
            modifier = Modifier.matchParentSize(),
        )
        Tag(
            text = AnnotatedString(
                text = "${formatPlaybackTime(item.positionMs)} / ${formatPlaybackTime(item.durationMs)}",
                spanStyle = SpanStyle(fontSize = 10.sp, letterSpacing = 0.sp),
            ),
            style = TagStyle.Glass,
            shape = RoundedCornerShape(4.dp),
            contentPadding = PaddingValues(horizontal = Theme.spacing.xs, vertical = 0.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(Theme.spacing.xs)
                .height(18.dp),
        )
    }
}

@Composable
private fun HistoryMetaRow(icon: ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.xs),
    ) {
        MikomiIcon(
            source = icon,
            contentDescription = null,
            size = IconSize.Small,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 进度角标：满一小时才带小时位，否则 00:00 */
private fun formatPlaybackTime(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
    }
}

/** 观看时间：年 / 月 / 日 时:分，时间戳缺失时如实标未知 */
private fun formatWatchedDate(epochMs: Long): String {
    if (epochMs <= 0L) return "未知时间"
    return SimpleDateFormat("yyyy年M月d日 HH:mm", Locale.getDefault()).format(Date(epochMs))
}
