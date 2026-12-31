package com.liomix.mikomi.feature.profile.history

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.component.Container
import com.liomix.mikomi.core.component.EmptyState
import com.liomix.mikomi.core.component.IconButton
import com.liomix.mikomi.core.component.IconButtonStyle
import com.liomix.mikomi.core.component.LocalToastState
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.componentpro.DeleteDialog
import com.liomix.mikomi.core.componentpro.DeleteState
import com.liomix.mikomi.core.componentpro.DeleteTarget
import com.liomix.mikomi.core.componentpro.shatter.ShatterHost
import com.liomix.mikomi.core.componentpro.rememberDeleteState
import com.liomix.mikomi.core.layout.BaseLayout
import com.liomix.mikomi.core.layout.shell.TopBar
import com.liomix.mikomi.core.model.WatchHistory
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.feature.profile.ProfileViewModel
import com.liomix.mikomi.feature.profile.shared.WatchHistoryRow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 日期分组卡片与个人页历史卡片同一圆角 */
private val HistoryGroupShape = RoundedCornerShape(20.dp)

/** 一组同一天的观看记录 */
private data class HistoryDayGroup(
    val label: String,
    val items: List<WatchHistory>,
)

/**
 * 观看历史完整页（个人页二级页）：不跟时间轴，按「天」分组卡片列表。
 *
 * 历史列表是「扫一眼、点开续播或清理」的检索型内容：日期只作时空锚点，
 * 竖向时间轴会占掉行首宽度、和已有 16:9 封面抢视觉重心，反而更难扫读；
 * 所以用每天一个圆角卡片 + 行间 1dp 发丝线，和在个人页里的历史区保持同一套视觉。
 *
 * 顶栏用 [TopBar] + [BaseLayout]，右侧垃圾桶按钮：
 * - 普通态点击进入多选态，每条记录右侧出现勾选框，点行切换选中；
 * - 多选态顶栏标题变为「已选 N 项」，右侧依次是「全选 / 全不选」与垃圾桶（确认删除所选）；
 * - 多选态下左上角返回与系统返回键都先退出多选，不直接离开页面；
 * - 点击垃圾桶确认后批量删除，弹窗沿用 error 语气的 [AlertDialog]。
 */
@Composable
fun ProfileHistoryScreen(
    onBack: () -> Unit,
    onHistoryClick: (WatchHistory) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // 历史尚未首次发射（读数中）时保持空白，只有确定为空列表才显示空态
    val loadedItems = state.history
    val items = loadedItems.orEmpty()
    val loaded = loadedItems != null
    val toast = LocalToastState.current
    val delete = rememberDeleteState()
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }

    // 列表变化（如别处删掉了某条）后修剪选中集合；全部删空时退出多选
    LaunchedEffect(loaded, items) {
        if (!loaded) return@LaunchedEffect
        val ids = items.map { it.animeId }.toSet()
        if (selected.any { it !in ids }) selected = selected intersect ids
        if (items.isEmpty()) {
            selecting = false
            selected = emptySet()
        }
    }

    BackHandler(enabled = selecting) {
        selecting = false
        selected = emptySet()
    }

    val allSelected = items.isNotEmpty() && selected.size == items.size
    BaseLayout(
        modifier = modifier,
        topBar = {
            TopBar(
                title = if (selecting) "已选 ${selected.size} 项" else "观看历史",
                onBack = {
                    if (selecting) {
                        selecting = false
                        selected = emptySet()
                    } else {
                        onBack()
                    }
                },
                firstAction = if (selecting) {
                    {
                        SelectAllAction(
                            allSelected = allSelected,
                            onClick = {
                                selected = if (allSelected) {
                                    emptySet()
                                } else {
                                    items.map { it.animeId }.toSet()
                                }
                            },
                        )
                    }
                } else {
                    null
                },
                secondAction = {
                    IconButton(
                        contentDescription = if (selecting) "删除所选历史" else "选择要删除的历史",
                        onClick = {
                            if (!selecting) {
                                selecting = true
                                selected = emptySet()
                            } else if (selected.isNotEmpty()) {
                                val ids = selected.toList()
                                delete.requestBatch(
                                    ids = ids,
                                    title = "确定删除选中的 ${ids.size} 条历史吗？",
                                    onDeleted = {
                                        selected = emptySet()
                                        selecting = false
                                        viewModel.removeHistory(ids)
                                        toast.show("已删除 ${ids.size} 条历史")
                                    },
                                )
                            }
                        },
                        enabled = !selecting || selected.isNotEmpty(),
                        style = IconButtonStyle.Plain,
                    ) {
                        MikomiIcon(
                            source = IconSource.Delete,
                            contentDescription = null,
                            size = IconSize.Large,
                        )
                    }
                },
            )
        },
        contentPadding = PaddingValues(
            horizontal = 14.dp,
            vertical = Theme.spacing.md,
        ),
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.md),
    ) {
        if (!loaded) {
            // 读数中：等真实历史到位，不闪空态
        } else if (items.isEmpty()) {
            Container(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp),
                shape = HistoryGroupShape,
                contentPadding = PaddingValues(),
            ) {
                EmptyState(
                    text = "暂无历史",
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            val groups = remember(items) { groupHistoryByDay(items) }
            // 宿主按滚动内容整块收：宽度铺满、高度由分组决定（滚动列高度无界，不能用 fillMaxSize）。
            // 尘粒画在全部日期卡片之上、顶栏与弹窗之下，跨分组删也不会被下一张卡盖住；分组间距收进内层 Column
            ShatterHost(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(Theme.spacing.md)) {
                    groups.forEach { group ->
                        HistoryGroupSection(
                            group = group,
                            delete = delete,
                            selecting = selecting,
                            selected = selected,
                            onItemClick = { item ->
                                if (selecting) {
                                    selected = if (item.animeId in selected) {
                                        selected - item.animeId
                                    } else {
                                        selected + item.animeId
                                    }
                                } else {
                                    onHistoryClick(item)
                                }
                            },
                            onItemLongClick = { item, windowOffset ->
                                delete.requestSingle(
                                    id = item.animeId,
                                    title = "你确定要删除「${item.animeTitle}」吗？",
                                    anchor = windowOffset,
                                    onDeleted = { viewModel.removeHistory(listOf(item.animeId)) },
                                )
                            },
                        )
                    }
                }
            }
        }
    }
    DeleteDialog(state = delete)
}

@Composable
private fun HistoryGroupSection(
    group: HistoryDayGroup,
    delete: DeleteState,
    selecting: Boolean,
    selected: Set<String>,
    onItemClick: (WatchHistory) -> Unit,
    onItemLongClick: (WatchHistory, windowOffset: Offset) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.xs),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Theme.spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = group.label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "${group.items.size} 条",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Container(
            modifier = Modifier.fillMaxWidth(),
            shape = HistoryGroupShape,
            contentPadding = PaddingValues(0.dp),
        ) {
            group.items.forEachIndexed { index, item ->
                DeleteTarget(
                    state = delete,
                    id = item.animeId,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    WatchHistoryRow(
                        item = item,
                        onClick = { onItemClick(item) },
                        onLongClick = { windowOffset -> onItemLongClick(item, windowOffset) },
                        selected = if (selecting) item.animeId in selected else null,
                    )
                }
                if (index < group.items.lastIndex) {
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

/** 多选态的「全选 / 全不选」纯文字按钮：塞在顶栏 48dp 动作槽里，主色字 */
@Composable
private fun SelectAllAction(
    allSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = Theme.dimension.minTouchTarget)
            .padding(horizontal = Theme.spacing.xxs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (allSelected) "全不选" else "全选",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

/** 按观看日期（本地时区）分组：保持最近在前，今天 / 昨天用相对标签，更早给年月日 */
private fun groupHistoryByDay(items: List<WatchHistory>): List<HistoryDayGroup> {
    val keyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val now = System.currentTimeMillis()
    val todayKey = keyFormat.format(Date(now))
    val yesterdayKey = keyFormat.format(Date(now - DAY_MILLIS))
    val grouped = LinkedHashMap<String, MutableList<WatchHistory>>()
    items.sortedByDescending { it.updatedAtEpochMs }.forEach { item ->
        val key = if (item.updatedAtEpochMs <= 0L) {
            UNKNOWN_DAY_KEY
        } else {
            keyFormat.format(Date(item.updatedAtEpochMs))
        }
        grouped.getOrPut(key) { mutableListOf() }.add(item)
    }
    return grouped.map { (key, list) ->
        val label = when (key) {
            UNKNOWN_DAY_KEY -> "未知时间"
            todayKey -> "今天"
            yesterdayKey -> "昨天"
            else -> SimpleDateFormat("yyyy年M月d日", Locale.getDefault())
                .format(Date(list.first().updatedAtEpochMs))
        }
        HistoryDayGroup(label = label, items = list)
    }
}

private const val DAY_MILLIS = 24L * 60L * 60L * 1000L
private const val UNKNOWN_DAY_KEY = "unknown"
