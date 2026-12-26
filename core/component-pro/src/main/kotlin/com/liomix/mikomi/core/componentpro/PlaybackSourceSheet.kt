package com.liomix.mikomi.core.componentpro

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.BottomSheet
import com.liomix.mikomi.core.component.Container
import com.liomix.mikomi.core.component.EmptyState
import com.liomix.mikomi.core.component.LottieIcon
import com.liomix.mikomi.core.component.LottiePlayback
import com.liomix.mikomi.core.component.R as ComponentR
import com.liomix.mikomi.core.component.Skeleton
import com.liomix.mikomi.core.component.SkeletonGroup
import com.liomix.mikomi.core.component.Tag
import com.liomix.mikomi.core.component.TagStyle
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.model.video.SourceProbe
import com.liomix.mikomi.core.model.video.VideoLine
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme
import kotlinx.coroutines.launch

/** 线路延迟配色档：0–400ms 绿、400–700ms 黄、700ms 以上红 */
private const val LatencyGoodMs = 400L
private const val LatencyFairMs = 700L

/** 底部播放按钮：只用 detail_play.json 动画本身当按钮，不加底与文字 */
private val PlayButtonSize = 88.dp

/** 当前线路描边宽度：比发丝线粗一档，压在卡片上看得出选中 */
private val SelectedBorderWidth = 1.5.dp

/** 刷新图标转一圈的时长：转完即代表这次刷新动作完成（随后才真正重新探测） */
private const val RefreshSpinMillis = 600

/** 底部小号标签的内边距：比默认胶囊收一档，作为角落辅助操作不抢播放按钮 */
@Composable
private fun compactTagPadding(): PaddingValues = PaddingValues(Theme.spacing.sm)

/**
 * 「播放选择」抽屉的状态：探源进度 + 结果 + 用户选中的源与线路。
 * 页面 ViewModel 持有，组件只按它呈现并发回调。
 */
data class PlaybackPickerState(
    val visible: Boolean = false,
    val isLoading: Boolean = false,
    val probes: List<SourceProbe> = emptyList(),
    val selectedSourceId: String? = null,
    val selectedLineName: String? = null,
    val errorMessage: String? = null,
)

/**
 * 播放源 / 线路选择抽屉：详情页「播放」与播放页「换源」共用的唯一选择入口。
 *
 * 版式自上而下：
 * - 可用源一行居中（云图标 + 源名，可点选；源多时横滑）；
 * - 选中源的线路列表（每行：route 图标 + `线路N · 共 M 集` + 延迟 wifi 图标；
 *   每条线路各用自己的剧集列表，集数自然可以不同）；
 *   已选线路描主题色边并以主题色显示文字；延迟按 ≤200ms 绿 / ≤500ms 黄 / 更久红；
 * - 底部只放 `detail_play.json` 动画本身当「开始播放」按钮（无文字无底），不可播时压暗，
 *   点击走重试。
 *
 * @param state 探源与选择状态
 * @param onDismissRequest 关闭抽屉
 * @param onSelectSource 选中某个可用源（页面据此把线路落到第一条）
 * @param onSelectLine 选中某源下的一条线路
 * @param onConfirm 播放按钮「开始播放」
 * @param onRetry 没有可播线路时播放按钮的重试探测
 */
@Composable
fun PlaybackSourceSheet(
    state: PlaybackPickerState,
    onDismissRequest: () -> Unit,
    onSelectSource: (sourceId: String) -> Unit,
    onSelectLine: (sourceId: String, lineName: String) -> Unit,
    onConfirm: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ready = state.probes.filterIsInstance<SourceProbe.Ready>()
    val selected = ready.firstOrNull { it.sourceId == state.selectedSourceId }
    val selectedLine = selected?.lines?.firstOrNull { it.name == state.selectedLineName }
    val canStart = selected != null && selectedLine != null

    BottomSheet(
        visible = state.visible,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
    ) {
        when {
            state.isLoading -> PickerSkeleton(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
            state.errorMessage != null -> EmptyState(
                text = "探测失败",
                actionText = "重试",
                onAction = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
            ready.isEmpty() -> EmptyState(
                text = "没有可用的视频源",
                actionText = "重试",
                onAction = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
            else -> {
                // 可用源：云图标 + 源名；一行居中，源多超出宽度时可横向滑动
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
                    ) {
                        ready.forEach { probe ->
                            Tag(
                                text = probe.sourceName,
                                style = TagStyle.Selectable,
                                icon = IconSource.Cloud,
                                selected = probe.sourceId == state.selectedSourceId,
                                onClick = { onSelectSource(probe.sourceId) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(Theme.spacing.md))
                // 选中源的线路：左 route 图标 + 线路名与集数，右侧延迟 wifi
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
                ) {
                    selected?.lines.orEmpty().forEach { line ->
                        LineRow(
                            line = line,
                            selected = line.name == state.selectedLineName,
                            onClick = { onSelectLine(selected!!.sourceId, line.name) },
                        )
                    }
                }
            }
        }

        // 底部一行：中间是播放按钮，两侧是普通小号标签 —— 左「插件源」（拼图）、右「刷新」
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Theme.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tag(
                style = TagStyle.Display,
                icon = IconSource.Puzzle,
                iconSize = IconSize.Small,
                contentPadding = compactTagPadding(),
                modifier = Modifier.semantics { contentDescription = "插件源" },
            )
            SheetPlayButton(
                canStart = canStart,
                isLoading = state.isLoading,
                onConfirm = onConfirm,
                onRetry = onRetry,
                modifier = Modifier.weight(1f),
            )
            RefreshTag(
                refreshing = state.isLoading,
                onRefresh = onRetry,
            )
        }
    }
}

/**
 * 右上角刷新标签：点一下图标原地转一圈（无波纹），转完才算这次刷新成功、随后才真正重新探测。
 * 转圈期间与正在加载期间不接受重复点击，避免叠加多个探测。
 */
@Composable
private fun RefreshTag(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val spin = remember { Animatable(0f) }
    var spinning by remember { mutableStateOf(false) }
    val busy = spinning || refreshing
    Tag(
        style = TagStyle.Display,
        icon = IconSource.Refresh,
        iconSize = IconSize.Small,
        contentPadding = compactTagPadding(),
        iconModifier = Modifier.rotate(spin.value),
        modifier = modifier
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = !busy,
                role = Role.Button,
            ) {
                if (spinning) return@clickable
                spinning = true
                scope.launch {
                    spin.snapTo(0f)
                    spin.animateTo(
                        targetValue = 360f,
                        animationSpec = tween(durationMillis = RefreshSpinMillis, easing = LinearEasing),
                    )
                    spinning = false
                    onRefresh()
                }
            }
            .semantics { contentDescription = "刷新" },
    )
}

/** 单条线路行：route 图标 + `线路N · 共 M 集` + 延迟 wifi 图标；点整行选中 */
@Composable
private fun LineRow(
    line: VideoLine,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val contentColor = if (selected) scheme.primary else scheme.onSurface
    val latency = line.latencyMs

    Container(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (selected) {
                    Modifier.border(SelectedBorderWidth, scheme.primary, shape)
                } else {
                    Modifier
                },
            )
            .semantics { this.selected = selected },
        shape = shape,
        contentPadding = PaddingValues(
            horizontal = Theme.spacing.md,
            vertical = Theme.spacing.md,
        ),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MikomiIcon(
                source = IconSource.Route,
                contentDescription = null,
                size = IconSize.Medium,
                tint = contentColor,
            )
            Spacer(Modifier.width(Theme.spacing.sm))
            Text(
                text = "${line.name} · 共${line.episodes.size}集",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(Theme.spacing.sm))
            val wifiColor = latencyColor(latency)
            Row(
                modifier = Modifier.semantics(mergeDescendants = true) {
                    contentDescription = latency?.let { "延迟 $it 毫秒" } ?: "延迟未知"
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MikomiIcon(
                    source = IconSource.Network,
                    contentDescription = null,
                    size = IconSize.Medium,
                    tint = wifiColor,
                )
                Spacer(Modifier.width(Theme.spacing.xxs))
                Text(
                    text = latency?.let { "${it}ms" } ?: "--ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = wifiColor,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 延迟 → 颜色：≤200ms 绿、≤500ms 黄、更久红；没有量到用中性文字色 */
@Composable
private fun latencyColor(latencyMs: Long?): Color {
    val tokens = Theme.color
    return when {
        latencyMs == null -> MaterialTheme.colorScheme.onSurfaceVariant
        latencyMs <= LatencyGoodMs -> tokens.green
        latencyMs <= LatencyFairMs -> tokens.yellow
        else -> tokens.red
    }
}

/**
 * 底部播放按钮：只有 `detail_play.json` 这只动画本身（没有背景、没有文字）。
 * 可播时点它开始播放；没有可播线路时压暗，点它触发重试；加载中不可点。
 */
@Composable
private fun SheetPlayButton(
    canStart: Boolean,
    isLoading: Boolean,
    onConfirm: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .alpha(if (canStart) 1f else 0.35f)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = !isLoading,
                    role = Role.Button,
                    onClick = if (canStart) onConfirm else onRetry,
                )
                .semantics { contentDescription = if (canStart) "开始播放" else "重试" },
        ) {
            LottieIcon(
                resId = ComponentR.raw.detail_play,
                contentDescription = null,
                size = PlayButtonSize,
                tint = null,
                playback = LottiePlayback.Play(),
            )
        }
    }
}

@Composable
private fun PickerSkeleton(modifier: Modifier = Modifier) {
    SkeletonGroup {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
        ) {
            // 源标签占位：与真实源标签行一致居中（一枚占位代表一行源）
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Skeleton(
                    modifier = Modifier
                        .width(120.dp)
                        .height(48.dp),
                    shape = MaterialTheme.shapes.medium,
                )
            }
            repeat(2) {
                Skeleton(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = MaterialTheme.shapes.medium,
                )
            }
        }
    }
}

/**
 * 用新的探源结果刷新选择状态：保留仍有效的已选源 / 已选线路；
 * 否则默认选第一个可用源的第一条线路（已安装顺序即优先级）。
 */
fun PlaybackPickerState.withProbes(probes: List<SourceProbe>): PlaybackPickerState {
    val ready = probes.filterIsInstance<SourceProbe.Ready>()
    val selected = ready.firstOrNull { it.sourceId == selectedSourceId } ?: ready.firstOrNull()
    val line = selected?.lines?.firstOrNull { it.name == selectedLineName }
        ?: selected?.lines?.firstOrNull()
    return copy(
        isLoading = false,
        errorMessage = null,
        probes = probes,
        selectedSourceId = selected?.sourceId,
        selectedLineName = line?.name,
    )
}

