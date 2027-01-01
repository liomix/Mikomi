package com.liomix.mikomi.feature.search.shared

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.liomix.mikomi.core.component.IconButton
import com.liomix.mikomi.core.component.IconButtonStyle
import com.liomix.mikomi.core.component.Tag
import com.liomix.mikomi.core.component.TagStyle
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.componentpro.DeleteConfirm
import com.liomix.mikomi.core.componentpro.DeleteDialog
import com.liomix.mikomi.core.componentpro.DeleteTarget
import com.liomix.mikomi.core.componentpro.rememberDeleteState
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme

/** 搜索历史最多露出两行，超过的部分收进 +x */
private const val HistoryMaxLines = 2

/** 标签流里普通标签槽位的 id；溢出标签按隐藏条数各占独立槽位 */
private const val TagFlowItemsSlot = "tag-flow-items"
private data class OverflowSlot(val hiddenCount: Int)

/**
 * 搜索历史区：标题行（左「搜索历史」、右清空图标）+ 最多两行的历史标签流。
 *
 * 标签全部用 [Tag]（展示形态），点击直接搜索；长按轻震后**不弹确认框**，该标签直接尘化、
 * 占位高度收拢，其余标签逐帧补位（长按本身就是删除手势，交给删除 Pro 的
 * [DeleteConfirm.Immediate]）。右上角清空（垃圾桶）先弹错误态确认框，确认后全部历史标签一起尘化清空。
 * 单个与一键删除都走删除 Pro 组件：震动、尘化与占位收拢共用同一套生命周期，
 * 尘粒由页面级 `ShatterHost` 画在内容之上、顶栏毛玻璃之下。
 *
 * 超过两行的部分不硬裁：标签流在最后一行放一枚 `+x` 标签（x 为未显示的条数），
 * 点击 `+x` 展开显示全部标签；展开后 `+x` 原位置变成末端的 chevron-up 收起圆钮，点它收回收起态；
 * 历史清空后重新从收起态开始。
 *
 * **整块退场**：历史区随可见性淡入 / 收起（高度收拢 + 淡出），不是最后一枚标签删完就整块消失；
 * 与下一区块（热搜）的间距由历史区自己带着，退场时连间距一起收拢，下方内容随之上移不跳。
 *
 * 只负责展示与交互，历史数据的增加、去重、删除与清空都由页面的 ViewModel 管。
 *
 * @param history 历史关键词，按展示顺序（新 → 旧）
 * @param onSearch 点某条历史标签：把关键词带回搜索框并提交
 * @param onDelete 删除单条历史（长按直接触发，尘化完成后回调）
 * @param onClear 清空全部历史（垃圾桶确认且全部标签尘化完成后触发）
 */
@Composable
internal fun SearchHistory(
    history: List<String>,
    onSearch: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasHistory = history.isNotEmpty()
    // 展开态只属于「有历史」的这段时间：清空后重新进场从收起态开始
    var expanded by rememberSaveable(hasHistory) { mutableStateOf(false) }
    val deleteState = rememberDeleteState()
    val motion = Theme.motion

    val itemContent: @Composable (Int) -> Unit = itemContent@{ index ->
        // 退场期间 AnimatedVisibility 仍在播收起动画，旧标签槽位会按新列表重组：
        // 索引超出当前历史（例如刚清空）就直接留空，不让旧索引越界
        val keyword = history.getOrNull(index) ?: return@itemContent
        // 每个历史标签各持一份删除外壳：长按直接尘化、占位高度收拢，其余标签跟着补位
        DeleteTarget(state = deleteState, id = keyword) {
            HistoryTag(
                keyword = keyword,
                onClick = { onSearch(keyword) },
                onLongClick = {
                    deleteState.requestSingle(
                        id = keyword,
                        confirm = DeleteConfirm.Immediate,
                        onDeleted = { onDelete(keyword) },
                    )
                },
            )
        }
    }

    AnimatedVisibility(
        visible = hasHistory,
        modifier = modifier.fillMaxWidth(),
        enter = expandVertically(tween(motion.standardMs, easing = motion.enterEasing)) +
            fadeIn(tween(motion.quickMs, easing = motion.enterEasing)),
        exit = shrinkVertically(tween(motion.standardMs, easing = motion.enterEasing)) +
            fadeOut(tween(motion.quickMs, easing = motion.enterEasing)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 自带与下一区块（热搜）的间距：退场时随本区一起收起，下方内容不会被瞬间顶上去
                .padding(bottom = Theme.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "搜索历史",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                // 清空是纯图标动作：无背景、无波纹（按钮规则的 Plain 形态）；
                // 确认弹窗与批量尘化交给删除 Pro 组件
                IconButton(
                    contentDescription = "清空搜索历史",
                    onClick = {
                        deleteState.requestBatch(
                            ids = history,
                            title = "确定清空全部搜索历史吗？",
                            confirmText = "清空",
                            onDeleted = onClear,
                        )
                    },
                    style = IconButtonStyle.Plain,
                ) {
                    MikomiIcon(
                        source = IconSource.Delete,
                        contentDescription = null,
                        size = IconSize.Medium,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (expanded) {
                // 展开态：铺全量标签，最后多一格是收起圆钮（chevron-up，取代原来的 +x），点它收回收起态
                TagFlowLayout(
                    itemCount = history.size + 1,
                    maxLines = Int.MAX_VALUE,
                    horizontalSpacing = Theme.spacing.sm,
                    verticalSpacing = Theme.spacing.sm,
                    modifier = Modifier.fillMaxWidth(),
                ) { index ->
                    if (index < history.size) {
                        itemContent(index)
                    } else {
                        CollapseTag(onClick = { expanded = false })
                    }
                }
            } else {
                TagFlowLayout(
                    itemCount = history.size,
                    maxLines = HistoryMaxLines,
                    horizontalSpacing = Theme.spacing.sm,
                    verticalSpacing = Theme.spacing.sm,
                    modifier = Modifier.fillMaxWidth(),
                    overflow = { hiddenCount ->
                        OverflowTag(
                            hiddenCount = hiddenCount,
                            onClick = { expanded = true },
                        )
                    },
                    itemContent = itemContent,
                )
            }
        }
    }

    DeleteDialog(state = deleteState)
}

/**
 * 标签流：左到右排，放不下换行，最多铺 [maxLines] 行；超出的条目收进一枚溢出标签。
 *
 * 不用 `FlowRowOverflow`（已弃用，且 `shownItemCount` 要在绘制/测量之后才可读，
 * 首帧在组合阶段读它会直接抛 `IllegalStateException`）：这里在**测量阶段**自己算排版 ——
 * 先量出每个标签的真实宽度贪心铺行；若超过 [maxLines]，可见标签从「行内能放下的最大前缀」往回退，
 * 直到末尾同行（或下一行开头）能摆下溢出标签（内容由 [overflow] 按隐藏条数给出），
 * 隐藏条数因此永远与真实排版一致。
 *
 * @param itemCount 标签总数
 * @param maxLines 最多显示的行数
 * @param overflow 溢出标签内容；入参是未显示的标签数。为 null 时不裁行数、不加溢出标签
 * @param itemContent 第 index 个标签的内容
 */
@Composable
private fun TagFlowLayout(
    itemCount: Int,
    maxLines: Int,
    horizontalSpacing: Dp,
    verticalSpacing: Dp,
    modifier: Modifier = Modifier,
    overflow: (@Composable (hiddenCount: Int) -> Unit)? = null,
    itemContent: @Composable (index: Int) -> Unit,
) {
    SubcomposeLayout(modifier = modifier) { constraints ->
        val hGap = horizontalSpacing.roundToPx()
        val vGap = verticalSpacing.roundToPx()
        val maxWidth = constraints.maxWidth

        if (itemCount == 0) {
            return@SubcomposeLayout layout(constraints.minWidth, 0) {}
        }

        // 1) 量出全部标签，贪心铺行：记下每项的行号、行内起点 x，以及每行已占右端与行高
        val items = subcompose(TagFlowItemsSlot) {
            repeat(itemCount) { index -> itemContent(index) }
        }.map { it.measure(Constraints(maxWidth = maxWidth)) }

        val slotRows = IntArray(itemCount)
        val slotXs = IntArray(itemCount)
        val rowEnds = ArrayList<Int>()
        val rowHeights = ArrayList<Int>()
        var row = 0
        var cursor = 0
        var rowHeight = 0
        for (i in 0 until itemCount) {
            val placeable = items[i]
            if (cursor > 0 && cursor + hGap + placeable.width > maxWidth) {
                rowEnds += cursor
                rowHeights += rowHeight
                row++
                cursor = 0
                rowHeight = 0
            }
            if (cursor > 0) cursor += hGap
            slotRows[i] = row
            slotXs[i] = cursor
            cursor += placeable.width
            if (placeable.height > rowHeight) rowHeight = placeable.height
        }
        rowEnds += cursor
        rowHeights += rowHeight

        // 2) 不需要溢出（展开态或全部标签都在 maxLines 内）：原样铺出全部
        if (overflow == null || slotRows[itemCount - 1] < maxLines) {
            val rowTops = rowTopsOf(rowHeights.toIntArray(), vGap)
            val height = rowTops.last() + rowHeights.last()
            val width = (rowEnds.maxOrNull() ?: 0).coerceIn(constraints.minWidth, maxWidth)
            return@SubcomposeLayout layout(width, height) {
                for (i in 0 until itemCount) {
                    items[i].placeRelative(slotXs[i], rowTops[slotRows[i]])
                }
            }
        }

        // 3) 超出 maxLines：前 visible 个标签铺满不超过 maxLines 行的最大前缀
        var visible = 1
        while (visible < itemCount && slotRows[visible] < maxLines) visible++
        var hidden = itemCount - visible
        var indicator: Placeable
        var indicatorRow: Int
        var indicatorX: Int
        while (true) {
            // 溢出标签的文字随 hidden 变宽（9 → 10 多一位）：每次按当前 hidden 现量
            indicator = subcompose(OverflowSlot(hidden)) { overflow(hidden) }
                .first().measure(Constraints(maxWidth = maxWidth))
            if (visible == 0) {
                // 极端情况（一个标签都留不下）：溢出标签单独占第一行
                indicatorRow = 0
                indicatorX = 0
                break
            }
            val last = visible - 1
            val lastEnd = slotXs[last] + items[last].width
            if (lastEnd + hGap + indicator.width <= maxWidth) {
                // 能接在最后一个可见标签后面
                indicatorRow = slotRows[last]
                indicatorX = lastEnd + hGap
                break
            }
            if (slotRows[last] + 1 < maxLines) {
                // 接不下就另起一行（仍在行数上限内）
                indicatorRow = slotRows[last] + 1
                indicatorX = 0
                break
            }
            // 这一行也摆不下：退掉一个可见标签（它变成隐藏，x 相应变大）再试
            visible--
            hidden = itemCount - visible
        }

        // 4) 只按可见标签 + 溢出标签结算行高与行顶 y
        val lastRow = maxOf(indicatorRow, if (visible > 0) slotRows[visible - 1] else 0)
        val heights = IntArray(lastRow + 1)
        for (i in 0 until visible) {
            val r = slotRows[i]
            if (items[i].height > heights[r]) heights[r] = items[i].height
        }
        if (indicator.height > heights[indicatorRow]) heights[indicatorRow] = indicator.height
        val rowTops = rowTopsOf(heights, vGap)
        val height = rowTops.last() + heights.last()
        var contentWidth = indicatorX + indicator.width
        for (i in 0 until visible) {
            val right = slotXs[i] + items[i].width
            if (right > contentWidth) contentWidth = right
        }
        val width = contentWidth.coerceIn(constraints.minWidth, maxWidth)
        layout(width, height) {
            for (i in 0 until visible) {
                items[i].placeRelative(slotXs[i], rowTops[slotRows[i]])
            }
            indicator.placeRelative(indicatorX, rowTops[indicatorRow])
        }
    }
}

/** 每行行顶的 y：行高 + 行间距累加 */
private fun rowTopsOf(rowHeights: IntArray, vGap: Int): IntArray {
    val tops = IntArray(rowHeights.size)
    var y = 0
    for (r in rowHeights.indices) {
        tops[r] = y
        y += rowHeights[r] + if (r < rowHeights.lastIndex) vGap else 0
    }
    return tops
}

/**
 * 单条历史标签：Tag 展示胶囊本身；点击搜索，长按由删除 Pro 接管（震动后直接尘化，不弹确认框）。
 */
@Composable
private fun HistoryTag(
    keyword: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.small
    Tag(
        text = keyword,
        style = TagStyle.Display,
        modifier = modifier
            .clip(shape)
            // 标签本身有底色：点击显示水波纹并裁在胶囊内；长按直接删除
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = "删除",
                onLongClick = onLongClick,
                onClick = onClick,
            ),
    )
}

/** 溢出「+x」标签：与历史标签同形，点击展开全部历史 */
@Composable
private fun OverflowTag(
    hiddenCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.small
    Tag(
        text = "+$hiddenCount",
        style = TagStyle.Display,
        modifier = modifier
            .clip(shape)
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
            ),
    )
}

/**
 * 收起圆钮：展开后接在标签流末尾（chevron-up），点击收回收起态。
 * 方形圆角（shapes.small，与 +x 文字标签同形）；不传内边距 —— 展示纯图标 Tag 自己按
 * labelLarge 行高反算四边内边距，与文字历史标签等高、四边等宽。
 */
@Composable
private fun CollapseTag(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.small
    Tag(
        style = TagStyle.Display,
        icon = IconSource.Collapse,
        iconSize = IconSize.Medium,
        shape = shape,
        modifier = modifier
            .clip(shape)
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = "收起搜索历史" },
    )
}
