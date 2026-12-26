package com.liomix.mikomi.feature.search.shared

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowOverflow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.IconButton
import com.liomix.mikomi.core.component.IconButtonStyle
import com.liomix.mikomi.core.component.Tag
import com.liomix.mikomi.core.component.TagStyle
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.component.rememberHaptic
import com.liomix.mikomi.core.theme.HapticToken
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme

/** 搜索历史最多露出两行，超过的部分收进 +x */
private const val HistoryMaxLines = 2

/** 长按后浮出的删除圆钮直径：比标签（36dp）小一档，居中盖在标签上不撑大格子 */
private val DeleteBadgeSize = 32.dp

/**
 * 搜索历史区：标题行（左「搜索历史」、右清空图标）+ 最多两行的历史标签流。
 *
 * 标签全部用 [Tag]（展示形态），点击直接搜索；长按给一次长按震动并进入删除态 ——
 * 该标签原地淡下去，几何中心浮出圆形 X 按钮（[IconButton]），点它删除这条记录；
 * 再点标签本体 / 另一条标签 / 清空按钮都会退出删除态。一次只允许一条标签处于删除态。
 *
 * 超过两行的部分不硬裁：用 [FlowRow] 的溢出槽位放一枚 `+x` 标签（x 为未显示的条数），
 * 点击 `+x` 展开显示全部标签；展开后不再出现溢出标签，历史清空后重新从收起态开始。
 *
 * 只负责展示与交互，历史数据的增加、去重、删除与清空都由页面的 ViewModel 管。
 *
 * @param history 历史关键词，按展示顺序（新 → 旧）
 * @param onSearch 点某条历史标签：把关键词带回搜索框并提交
 * @param onDelete 删除单条历史（长按后的 X 按钮触发）
 * @param onClear 清空全部历史（右上角删除图标触发）
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchHistory(
    history: List<String>,
    onSearch: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (history.isEmpty()) return

    var expanded by rememberSaveable { mutableStateOf(false) }
    // 当前处于删除态的标签：null 表示没有；删除 / 点击别处都清掉
    var armedKeyword by remember { mutableStateOf<String?>(null) }
    val haptic = rememberHaptic()

    // 历史被外部删掉（或清空）时把删除态一起收掉，避免留下指向不存在条目的浮层
    LaunchedEffect(history, armedKeyword) {
        if (armedKeyword != null && armedKeyword !in history) armedKeyword = null
    }

    Column(
        modifier = modifier.fillMaxWidth(),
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
            // 清空是纯图标动作：无背景、无波纹（按钮规则的 Plain 形态）
            IconButton(
                contentDescription = "清空搜索历史",
                onClick = {
                    armedKeyword = null
                    onClear()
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

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
            maxLines = if (expanded) Int.MAX_VALUE else HistoryMaxLines,
            overflow = if (expanded) {
                FlowRowOverflow.Visible
            } else {
                FlowRowOverflow.expandIndicator {
                    // 溢出槽位里不展示真实标签，只露出一枚 +x；x = 没显示出来的条数
                    val hiddenCount = totalItemCount - shownItemCount
                    if (hiddenCount > 0) {
                        OverflowTag(
                            hiddenCount = hiddenCount,
                            onClick = { expanded = true },
                        )
                    }
                }
            },
        ) {
            history.forEach { keyword ->
                HistoryTag(
                    keyword = keyword,
                    armed = armedKeyword == keyword,
                    onClick = {
                        if (armedKeyword != null) {
                            // 已有删除浮层时，点标签本体只收起浮层，不误触发搜索
                            armedKeyword = null
                        } else {
                            onSearch(keyword)
                        }
                    },
                    onLongClick = {
                        haptic(HapticToken.LongPress)
                        armedKeyword = keyword
                    },
                    onDelete = {
                        armedKeyword = null
                        onDelete(keyword)
                    },
                )
            }
        }
    }
}

/**
 * 单条历史标签：Tag 展示胶囊 + 长按后的删除浮层。
 * 删除态时标签内容压暗（保留胶囊底），中心浮出圆形 X 按钮；浮层只出现在标签边界内，
 * 不改变 FlowRow 的行高与换行位置。
 */
@Composable
private fun HistoryTag(
    keyword: String,
    armed: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.small
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Tag(
            text = keyword,
            style = TagStyle.Display,
            modifier = Modifier
                .clip(shape)
                // 标签本身有底色：点击显示水波纹并裁在胶囊内；长按触发震动 + 删除态
                .combinedClickable(
                    role = Role.Button,
                    onLongClickLabel = "删除",
                    onLongClick = onLongClick,
                    onClick = onClick,
                )
                .graphicsLayer {
                    // 删除态时把标签文字压暗，避免和居中的 X 叠读成一团
                    alpha = if (armed) 0.28f else 1f
                },
        )

        AnimatedVisibility(
            visible = armed,
            enter = fadeIn(tween(Theme.motion.quickMs)) +
                scaleIn(tween(Theme.motion.quickMs), initialScale = 0.8f),
            exit = fadeOut(tween(Theme.motion.quickMs)) +
                scaleOut(tween(Theme.motion.quickMs), targetScale = 0.8f),
        ) {
            IconButton(
                contentDescription = "删除 $keyword",
                onClick = onDelete,
                style = IconButtonStyle.Tinted,
                size = DeleteBadgeSize,
            ) {
                MikomiIcon(
                    source = IconSource.Close,
                    contentDescription = null,
                    size = IconSize.Small,
                )
            }
        }
    }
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
