package com.liomix.mikomi.feature.detail.shared

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.liomix.mikomi.core.component.RegionEnterState
import com.liomix.mikomi.core.component.Skeleton
import com.liomix.mikomi.core.component.SkeletonGroup
import com.liomix.mikomi.core.component.Tag
import com.liomix.mikomi.core.component.staggeredReveal
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.theme.Theme

/** 简介折叠态展示行数 */
private const val SynopsisCollapsedLines = 4

private const val SynopsisTitle = "简介"
private const val TagsTitle = "标签"
private const val EmptySynopsis = "暂无简介"

/**
 * 概览内容区：从上到下是「简介」「标签」两段。
 *
 * 只是页面内容的一段，不持有数据：给一部 [Anime] 就按当前数据画；
 * 摘要还在加载（只有入场预览的封面/标题）时用同构骨架占位，数据到达后原地替换。
 *
 * @param anime 要展示的番剧
 * @param isLoading 摘要是否还在加载：为 true 时整段显示骨架，不把“暂无”当成真实空值
 * @param enter 概览区入场时钟：由页面持有（切标签时内容区会重建，时钟不能跟着重建），两块内容按序错峰
 */
@Composable
internal fun DetailOverviewContent(
    anime: Anime,
    isLoading: Boolean,
    enter: RegionEnterState,
    modifier: Modifier = Modifier,
) {
    if (isLoading) {
        OverviewSkeleton(modifier = modifier)
        return
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.xl),
    ) {
        SynopsisSection(
            synopsis = anime.synopsis,
            modifier = Modifier.staggeredReveal(index = 0, enter = enter),
        )
        if (anime.genres.isNotEmpty()) {
            TagsSection(
                tags = anime.genres,
                modifier = Modifier.staggeredReveal(index = 1, enter = enter),
            )
        }
    }
}

/**
 * 简介：默认最多四行，只有文本真的排不下时才出现「展开 / 收起」。
 *
 * 数据层映射时已经提取过中文段落（见 `extractChineseSummary`），这里只判空；
 * 是否可展开由排版结果 `hasVisualOverflow` 判定，不按字数猜行数；
 * 展开/收起用 `animateContentSize` 平滑过渡高度，曲线与时长取 [Theme.motion]。
 */
@Composable
private fun SynopsisSection(
    synopsis: String?,
    modifier: Modifier = Modifier,
) {
    val text = synopsis?.trim()?.takeIf { it.isNotEmpty() }
    // 文本内容变化（如缓存刷新到新简介）时重新从折叠态开始测量
    var expanded by rememberSaveable(text) { mutableStateOf(false) }
    var canExpand by remember(text) { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.md),
    ) {
        SectionTitle(SynopsisTitle)
        // 只在「有展开按钮」时才挂尺寸动画：首次测量补出按钮的那次高度变化与动画节点同帧出现，
        // 按首帧直接落位、不播动画；之后用户点展开 / 收起才走 animateContentSize。
        // 否则每次切回概览标签，简介补出按钮把下方的标签区顶下去，像标签区重播了一次入场
        Column(
            modifier = if (canExpand) {
                Modifier.animateContentSize(
                    animationSpec = tween(
                        durationMillis = Theme.motion.standardMs,
                        easing = Theme.motion.enterEasing,
                    ),
                )
            } else {
                Modifier
            },
        ) {
            Text(
                text = text ?: EmptySynopsis,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else SynopsisCollapsedLines,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { layout ->
                    // 展开态不更新，避免收起按钮在展开后消失
                    if (!expanded) {
                        canExpand = layout.hasVisualOverflow
                    }
                },
            )
            if (canExpand) {
                ExpandToggle(
                    expanded = expanded,
                    onClick = { expanded = !expanded },
                    modifier = Modifier.padding(top = Theme.spacing.sm),
                )
            }
        }
    }
}

/** 标签：全部按顺序流式换行展示，只读胶囊由 [Tag] 展示形态承担 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagsSection(
    tags: List<String>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.md),
    ) {
        SectionTitle(TagsTitle)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
        ) {
            tags.forEach { tag ->
                Tag(text = tag)
            }
        }
    }
}

@Composable
private fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier,
    )
}

@Composable
private fun ExpandToggle(
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = if (expanded) "收起" else "展开",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = Theme.spacing.xs),
    )
}

/** 概览加载骨架：简介段落 + 标签胶囊，与真实内容同构；自套 [SkeletonGroup] 共用一拍扫光 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverviewSkeleton(modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val typography = MaterialTheme.typography
    val headingHeight = with(density) { typography.titleMedium.lineHeight.toDp() }
    val bodyHeight = with(density) { typography.bodyLarge.lineHeight.toDp() }
    val shapes = MaterialTheme.shapes
    val chipWidths = listOf(
        Theme.spacing.xxxl,
        Theme.spacing.xxxl + Theme.spacing.lg,
        Theme.spacing.xxl + Theme.spacing.xl,
        Theme.spacing.xxxl + Theme.spacing.xl,
        Theme.spacing.xxxl,
        Theme.spacing.xxl + Theme.spacing.xl,
    )

    SkeletonGroup {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.xl),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Theme.spacing.md)) {
                Skeleton(
                    modifier = Modifier
                        .width(Theme.spacing.xxxl)
                        .height(headingHeight),
                    shape = shapes.extraSmall,
                )
                Skeleton(Modifier.fillMaxWidth().height(bodyHeight), shape = shapes.small)
                Skeleton(Modifier.fillMaxWidth().height(bodyHeight), shape = shapes.small)
                Skeleton(Modifier.fillMaxWidth(0.62f).height(bodyHeight), shape = shapes.small)
            }
            Column(verticalArrangement = Arrangement.spacedBy(Theme.spacing.md)) {
                Skeleton(
                    modifier = Modifier
                        .width(Theme.spacing.xxxl)
                        .height(headingHeight),
                    shape = shapes.extraSmall,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
                ) {
                    chipWidths.forEach { chipWidth ->
                        Skeleton(
                            modifier = Modifier
                                .width(chipWidth)
                                .height(Theme.spacing.xxl),
                            shape = shapes.small,
                        )
                    }
                }
            }
        }
    }
}
