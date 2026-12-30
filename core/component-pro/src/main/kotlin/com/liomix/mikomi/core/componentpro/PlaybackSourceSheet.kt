package com.liomix.mikomi.core.componentpro

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.BottomSheet
import com.liomix.mikomi.core.component.Container
import com.liomix.mikomi.core.component.EmptyState
import com.liomix.mikomi.core.component.IconButton
import com.liomix.mikomi.core.component.IconButtonStyle
import com.liomix.mikomi.core.component.LottieIcon
import com.liomix.mikomi.core.component.LottiePlayback
import com.liomix.mikomi.core.component.R as ComponentR
import com.liomix.mikomi.core.component.RefreshState
import com.liomix.mikomi.core.component.Skeleton
import com.liomix.mikomi.core.component.SkeletonGroup
import com.liomix.mikomi.core.component.Tag
import com.liomix.mikomi.core.component.TagStyle
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.component.rememberRefreshState
import com.liomix.mikomi.core.model.video.SourceProbe
import com.liomix.mikomi.core.model.video.VideoLine
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme

/** 线路延迟配色档：0–400ms 绿、400–700ms 黄、700ms 以上红 */
private const val LatencyGoodMs = 400L
private const val LatencyFairMs = 700L

/** 底部播放圆钮直径：IconButton 的尺寸，同时也是里面 `detail_play.json` 的盒子 */
private val PlayButtonSize = 88.dp

/** 不可播放时播放圆钮的压暗透明度 */
private const val DisabledPlayAlpha = 0.35f

/** 当前线路描边宽度：比发丝线粗一档，压在卡片上看得出选中 */
private val SelectedBorderWidth = 1.5.dp

/** 刷新中图标匀速转一圈的时长：循环到刷新结束为止 */
private const val RefreshSpinMillis = 600

/** 匀速转一整圈的角度 */
private const val SpinDegrees = 360f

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
 *   已选线路描主题色边并以主题色显示文字；延迟按 ≤400ms 绿 / ≤700ms 黄 / 更久红；
 * - 底部是播放圆钮（[IconButton] 纯图标无背景，内嵌 `detail_play.json` 动画本身）与右下角
 *   刷新圆钮（[IconButton] 淡主题色圆底）；左下角「插件源」同样是淡主题色圆底的 [IconButton]。
 *   不可播时播放圆钮压暗禁用，点击它不再触发任何刷新或重播，重试只归刷新圆钮 / 空态里的重试入口。
 *
 * 播放圆钮的 Lottie 只在进入组合时播一遍并停在末帧：点击既不重播它，也不换 key / 重建它。
 * 所有刷新入口（刷新圆钮、失败 / 空态的重试）统一走 [RefreshState] 的同一道闸门：
 * 同时只探测一趟，探测结束才停转圈，并进入冷却挡住连点。
 *
 * @param state 探源与选择状态
 * @param onDismissRequest 关闭抽屉
 * @param onSelectSource 选中某个可用源（页面据此把线路落到第一条）
 * @param onSelectLine 选中某源下的一条线路
 * @param onConfirm 播放按钮「开始播放」
 * @param onRefresh 刷新动作（挂起）：重新探测所有源，等探测结束才返回
 */
@Composable
fun PlaybackSourceSheet(
    state: PlaybackPickerState,
    onDismissRequest: () -> Unit,
    onSelectSource: (sourceId: String) -> Unit,
    onSelectLine: (sourceId: String, lineName: String) -> Unit,
    onConfirm: () -> Unit,
    onRefresh: suspend () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ready = state.probes.filterIsInstance<SourceProbe.Ready>()
    val selected = ready.firstOrNull { it.sourceId == state.selectedSourceId }
    val selectedLine = selected?.lines?.firstOrNull { it.name == state.selectedLineName }
    val canStart = selected != null && selectedLine != null
    // 抽屉没有下拉手势：普通刷新只靠控制器本身就是完整成品，不必再套下拉容器
    val refreshState = rememberRefreshState(onRefresh)

    BottomSheet(
        visible = state.visible,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
    ) {
        when {
            // 骨架只在「还没有任何结果」时撑住整块；已有源就先上屏，剩余源边测边补
            state.isLoading && ready.isEmpty() -> PickerSkeleton(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
            ready.isEmpty() && state.errorMessage != null -> EmptyState(
                text = "探测失败",
                actionText = "重试",
                onAction = { refreshState.refresh() },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
            ready.isEmpty() -> EmptyState(
                text = "没有可用的视频源",
                actionText = "重试",
                onAction = { refreshState.refresh() },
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
                        verticalAlignment = Alignment.CenterVertically,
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
                        // 还有源在测：行尾补一枚占位胶囊，不打断已有源的展示
                        if (state.isLoading) {
                            Skeleton(
                                modifier = Modifier
                                    .width(72.dp)
                                    .height(48.dp),
                                shape = MaterialTheme.shapes.medium,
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

        // 底部一行：左「插件源」纯图标按钮、中间播放纯图标按钮、右刷新圆钮
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Theme.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                contentDescription = "插件源",
                onClick = {},
            ) {
                MikomiIcon(
                    source = IconSource.Puzzle,
                    contentDescription = null,
                    size = IconSize.Medium,
                )
            }
            SheetPlayButton(
                canStart = canStart,
                // 已有可选源就能开播，不必等其余源测完
                enabled = true,
                onConfirm = onConfirm,
                modifier = Modifier.weight(1f),
            )
            RefreshButton(
                refreshState = refreshState,
                loading = state.isLoading,
            )
        }
    }
}

/**
 * 右下角刷新圆钮：直接用 [IconButton] 成品，点一下走刷新闸门（与失败 / 空态的重试共享单飞与冷却）。
 * 转圈只跟闸门刷新（`refreshState.isRefreshing`）：首次探测由骨架表达，圆钮不自己转；
 * 探测中 / 冷却期禁用，避免把「还在首次加载」看成圆钮自己在刷新。
 */
@Composable
private fun RefreshButton(
    refreshState: RefreshState,
    loading: Boolean,
    modifier: Modifier = Modifier,
) {
    // 转速只在绘制阶段读：逐帧旋转不触发重组
    val angle = remember { Animatable(0f) }
    val spinning = refreshState.isRefreshing
    LaunchedEffect(spinning) {
        if (!spinning) {
            angle.snapTo(0f)
            return@LaunchedEffect
        }
        angle.snapTo(0f)
        angle.animateTo(
            targetValue = SpinDegrees,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = RefreshSpinMillis, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
        )
    }
    IconButton(
        contentDescription = "刷新",
        onClick = { refreshState.refresh() },
        modifier = modifier,
        enabled = !loading && refreshState.canRefresh,
    ) {
        MikomiIcon(
            source = IconSource.Refresh,
            contentDescription = null,
            modifier = Modifier.graphicsLayer { rotationZ = angle.value },
            size = IconSize.Medium,
        )
    }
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

/** 延迟 → 颜色：≤400ms 绿、≤700ms 黄、更久红；没有量到用中性文字色 */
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
 * 底部播放圆钮：直接用 [IconButton] 的纯图标无背景形态（`detail_play.json` 原色，不上底色），
 * 可播时点它开始播放；没有可播线路 / 探测中禁用并压暗，点击不会再刷新或重播动画。
 * Lottie 只在进入组合时播一遍并停在末帧：点击不改变 playback、不换 key，因此不重播。
 */
@Composable
private fun SheetPlayButton(
    canStart: Boolean,
    enabled: Boolean,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        contentDescription = "开始播放",
        onClick = onConfirm,
        modifier = modifier.alpha(if (canStart) 1f else DisabledPlayAlpha),
        enabled = canStart && enabled,
        style = IconButtonStyle.Plain,
        size = PlayButtonSize,
    ) {
        LottieIcon(
            resId = ComponentR.raw.detail_play,
            contentDescription = null,
            size = PlayButtonSize,
            tint = null,
            playback = LottiePlayback.Play(iterations = 1),
        )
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
 *
 * [loading] 表示后台还有源在测：渐进式结果期间保持 true，直到整批探测结束。
 */
fun PlaybackPickerState.withProbes(
    probes: List<SourceProbe>,
    loading: Boolean = false,
): PlaybackPickerState {
    val ready = probes.filterIsInstance<SourceProbe.Ready>()
    val selected = ready.firstOrNull { it.sourceId == selectedSourceId } ?: ready.firstOrNull()
    val line = selected?.lines?.firstOrNull { it.name == selectedLineName }
        ?: selected?.lines?.firstOrNull()
    return copy(
        isLoading = loading,
        errorMessage = null,
        probes = probes,
        selectedSourceId = selected?.sourceId,
        selectedLineName = line?.name,
    )
}

