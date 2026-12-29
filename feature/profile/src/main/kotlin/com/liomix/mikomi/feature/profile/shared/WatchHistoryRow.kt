package com.liomix.mikomi.feature.profile.shared

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liomix.mikomi.core.component.Image
import com.liomix.mikomi.core.component.Tag
import com.liomix.mikomi.core.component.TagStyle
import com.liomix.mikomi.core.component.TextScrolling
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.model.WatchHistory
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 封面缩略图宽：140dp 下 16:9 高约 79dp，横版画面叠时长角标 */
private val HistoryCoverWidth = 140.dp

/** 横版封面裁切重心：横向居中、纵向略微上移（-1 贴顶、0 居中、1 贴底） */
private val HistoryCoverAlignment = BiasAlignment(horizontalBias = 0f, verticalBias = -0.25f)

/**
 * 观看历史的一行：个人页「历史」标签与历史二级页共用的唯一行组件。
 *
 * 左侧 16:9 封面并在右下角叠毛玻璃进度角标；右侧标题（超长滚动）、视频源-线路、观看时间。
 * 点击 / 长按由同一套手势处理并自带水波纹；[onLongClick] 为 null 时不响应长按。
 *
 * @param selected 选择模式标记：null = 普通模式（不显示勾选框）；true / false = 选择模式下的选中态
 * @param onLongClick 长按回调，带窗口坐标（用于跟手弹窗）；不传则不接收长按
 */
@Composable
internal fun WatchHistoryRow(
    item: WatchHistory,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: ((windowOffset: Offset) -> Unit)? = null,
    selected: Boolean? = null,
) {
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val interactionSource = remember { MutableInteractionSource() }
    val indication = LocalIndication.current
    val currentClick by rememberUpdatedState(onClick)
    val currentLongClick by rememberUpdatedState(onLongClick)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coordinates = it }
            // 不用 clickable 是因为要拿长按落点；水波纹用同一套 PressInteraction 自己驱动，
            // 保留与 clickable 一致的点按 / 长按反馈（容器已按圆角裁剪，波纹自然收在卡片里）
            .indication(interactionSource = interactionSource, indication = indication)
            .pointerInput(item.animeId) {
                detectTapGestures(
                    onPress = { pressOffset ->
                        val press = PressInteraction.Press(pressOffset)
                        interactionSource.emit(press)
                        val released = tryAwaitRelease()
                        interactionSource.emit(
                            if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press),
                        )
                    },
                    onTap = { currentClick() },
                    onLongPress = { local ->
                        // 本地坐标换算成窗口坐标，交给弹窗做「跟手」定位
                        currentLongClick?.invoke(coordinates?.localToWindow(local) ?: local)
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
            HistoryEpisodeRow(
                episodeNumber = item.episodeNumber,
                episodeTitle = item.episodeTitle,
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
            Text(
                text = remember(item.updatedAtEpochMs) { formatWatchedDate(item.updatedAtEpochMs) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (selected != null) {
            SelectionMark(selected = selected)
        }
    }
}

/** 选择模式的圆形勾选框：选中填充主题色 + 对勾，未选中只画描边 */
@Composable
private fun SelectionMark(selected: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (selected) scheme.primary else Color.Transparent)
            .border(
                width = 1.5.dp,
                color = if (selected) scheme.primary else scheme.outline,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            MikomiIcon(
                source = IconSource.Check,
                contentDescription = null,
                size = IconSize.Small,
                tint = scheme.onPrimary,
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

/** 剧集信息行：品牌图标 + 第 x 集 + 该集小标题（过长时匀速滚动） */
@Composable
private fun HistoryEpisodeRow(episodeNumber: Int, episodeTitle: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.xs),
    ) {
        MikomiIcon(
            source = IconSource.Bilibili,
            contentDescription = null,
            size = IconSize.Small,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "第${episodeNumber}集",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        if (episodeTitle.isNotBlank()) {
            TextScrolling(
                text = episodeTitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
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
