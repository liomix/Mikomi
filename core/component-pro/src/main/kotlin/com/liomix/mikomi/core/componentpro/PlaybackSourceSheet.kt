package com.liomix.mikomi.core.componentpro

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.BottomDrawer
import com.liomix.mikomi.core.component.Button
import com.liomix.mikomi.core.component.Skeleton
import com.liomix.mikomi.core.component.SkeletonGroup
import com.liomix.mikomi.core.component.Tag
import com.liomix.mikomi.core.component.TagStyle
import com.liomix.mikomi.core.model.video.SourceProbe
import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.theme.Theme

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
 * 高度用 [BottomDrawer] 默认档位；内容分三块：标题（番名已由宿主页面展示，这里只写本集）、
 * 可滚动主体（加载骨架 / 可用源与线路 / 不可用源原因）、底部主按钮。
 * 默认选中由页面给出；没有可用源时主按钮变为「重试」，不在前端偷偷换源。
 *
 * @param state 探源与选择状态
 * @param episodeLabel 本集说明（如「第 1 集」）
 * @param onDismissRequest 关闭抽屉
 * @param onSelectSource 选中某个可用源（页面据此把线路落到第一条）
 * @param onSelectLine 选中某源下的一条线路
 * @param onConfirm 主按钮「开始播放」
 * @param onRetry 无可用源时的重试探测
 */
@Composable
fun PlaybackSourceSheet(
    state: PlaybackPickerState,
    episodeLabel: String,
    onDismissRequest: () -> Unit,
    onSelectSource: (sourceId: String) -> Unit,
    onSelectLine: (sourceId: String, lineName: String) -> Unit,
    onConfirm: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BottomDrawer(
        visible = state.visible,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
    ) {
        Text(
            text = "选择播放源",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(Theme.spacing.xxs))
        Text(
            text = episodeLabel,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Theme.spacing.md))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            when {
                state.isLoading -> PickerSkeleton()
                state.errorMessage != null -> PickerMessage(
                    title = "探测失败",
                    description = state.errorMessage,
                )
                state.probes.isEmpty() -> PickerMessage(
                    title = "没有可用的视频源",
                    description = "请先启用视频源，或稍后重试",
                )
                else -> PickerBody(
                    state = state,
                    onSelectSource = onSelectSource,
                    onSelectLine = onSelectLine,
                )
            }
        }

        Spacer(Modifier.height(Theme.spacing.md))
        val ready = state.probes.filterIsInstance<SourceProbe.Ready>()
        val canStart = ready.any { it.sourceId == state.selectedSourceId } &&
            ready.firstOrNull { it.sourceId == state.selectedSourceId }
                ?.lines
                ?.any { it.name == state.selectedLineName } == true
        Button(
            text = when {
                state.isLoading -> "正在探测…"
                canStart -> "开始播放"
                else -> "重试"
            },
            onClick = if (canStart) onConfirm else onRetry,
            enabled = !state.isLoading,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PickerBody(
    state: PlaybackPickerState,
    onSelectSource: (String) -> Unit,
    onSelectLine: (String, String) -> Unit,
) {
    val ready = state.probes.filterIsInstance<SourceProbe.Ready>()
    val failed = state.probes.filterIsInstance<SourceProbe.Failed>()
    val selected = ready.firstOrNull { it.sourceId == state.selectedSourceId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        if (ready.isNotEmpty()) {
            Text(
                text = "可用源",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Theme.spacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
            ) {
                ready.forEach { probe ->
                    Tag(
                        text = probe.sourceName,
                        style = TagStyle.Selectable,
                        selected = probe.sourceId == state.selectedSourceId,
                        onClick = { onSelectSource(probe.sourceId) },
                    )
                }
            }
        }

        if (selected != null) {
            Spacer(Modifier.height(Theme.spacing.lg))
            Text(
                text = "线路",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Theme.spacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
            ) {
                selected.lines.forEach { line ->
                    Tag(
                        text = line.name,
                        style = TagStyle.Selectable,
                        selected = line.name == state.selectedLineName,
                        onClick = { onSelectLine(selected.sourceId, line.name) },
                    )
                }
            }
            val line = selected.lines.firstOrNull { it.name == state.selectedLineName }
            if (line != null) {
                Spacer(Modifier.height(Theme.spacing.sm))
                Text(
                    text = "共 ${line.episodes.size} 集",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (failed.isNotEmpty()) {
            Spacer(Modifier.height(Theme.spacing.lg))
            Text(
                text = "不可用源",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Theme.spacing.xs))
            failed.forEach { probe ->
                Text(
                    text = "${probe.sourceName} · ${probe.reason.label()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = Theme.spacing.xxs),
                )
            }
        }
    }
}

@Composable
private fun PickerSkeleton() {
    SkeletonGroup {
        Column(verticalArrangement = Arrangement.spacedBy(Theme.spacing.sm)) {
            repeat(3) {
                Skeleton(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = MaterialTheme.shapes.small,
                )
            }
        }
    }
}

@Composable
private fun PickerMessage(
    title: String,
    description: String?,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = Theme.spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        if (!description.isNullOrBlank()) {
            Spacer(Modifier.height(Theme.spacing.xs))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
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

private fun VideoFailureReason.label(): String = when (this) {
    VideoFailureReason.RuleBroken -> "规则损坏"
    VideoFailureReason.UnsupportedEngine -> "不支持的引擎"
    VideoFailureReason.SourceNotFound -> "源不存在"
    VideoFailureReason.NetworkError -> "网络不可用"
    VideoFailureReason.HttpError -> "站点响应异常"
    VideoFailureReason.NoResults -> "未搜索到该番"
    VideoFailureReason.NoEpisodes -> "没找到剧集"
    VideoFailureReason.NoStream -> "没找到播放地址"
    VideoFailureReason.StreamUnreachable -> "播放地址无法访问"
}
