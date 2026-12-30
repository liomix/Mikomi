package com.liomix.mikomi.feature.player.shared

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Container
import com.liomix.mikomi.core.component.EmptyState
import com.liomix.mikomi.core.component.IconButton
import com.liomix.mikomi.core.component.LocalToastState
import com.liomix.mikomi.core.component.Skeleton
import com.liomix.mikomi.core.component.SkeletonGroup
import com.liomix.mikomi.core.component.Tag
import com.liomix.mikomi.core.component.TextScrolling
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.feature.player.EpisodeItem
import com.liomix.mikomi.feature.player.EpisodeOrder

/** 卡片最小宽度：手机 360dp 屏扣掉两侧 lg 与两格间距后正好 3 列（104dp） */
private val EpisodeCardMinWidth = 100.dp

/** 卡片高度：主行 20 + 副行 16 + 间隙 2 + 上下留白 16 = 54，再留一点呼吸 */
private val EpisodeCardHeight = 60.dp

/** 当前集描边宽度：比发丝线粗一档，压在玻璃卡上看得见 */
private val SelectedBorderWidth = 1.5.dp

/** 骨架屏铺多少张卡：手机 3 列 × 4 行，首屏刚好铺满即止 */
private const val EpisodeSkeletonCount = 12

/** 「共 NN 集」标签骨架的宽度：14sp 下「共 12 集」约 52 + 两侧 md 内边距 */
private val CountTagSkeletonWidth = 76.dp

/**
 * 播放页「剧集」标签内容：头部一行（左排序胶囊、右「共 N 集」标签）+ 选集网格。
 *
 * 头部：
 * - 左侧总集数用只读 [Tag] 显示「共 N 集」，其中集数数字用主题色（富文本）；
 * - 右侧排序按钮用 [IconButton] 包裹 `IconSource.Sort`（纯图标圆形淡主题色底），
 *   正序朝上、倒序翻转 180°；圆径按左侧集数 Tag 实测高度取值，两枚控件等高；
 *   点击切换方向并弹 Toast 说明切到了哪一序。
 *
 * 网格：[GridCells.Adaptive] 按最小卡宽自适应列数（手机 3 列、宽屏更多），
 * 排序在组件内按集号稳定排序，页面只声明方向与回调。
 * 每张卡片用 [Container]（唯一卡片底），当前集以主题色描边 + 主行主题色标出；
 * 无副行时主行在卡内垂直居中。
 *
 * 加载态走 [Skeleton]：头部两枚胶囊位 + 与真实网格**同规格**（列宽、间距、内边距、卡高）的卡片位，
 * 整组共用 [SkeletonGroup] 的一拍扫光；数据到位时只换底色与文字，位置尺寸不动。
 *
 * @param episodes 原始选集（顺序不限，组件按 [order] 排序）
 * @param isLoading 是否加载中：为 true 时整个内容区显示骨架屏
 * @param selectedEpisodeId 当前播放集的 id；为 null 时没有卡片高亮
 * @param order 排序方向
 * @param onOrderToggle 点排序胶囊切换方向
 * @param onEpisodeClick 点某一张卡片
 * @param gridState 网格滚动状态；外部要看滚动进度 / 回到顶部时传同一个 state
 * @param bottomContentPadding 网格底部内边距；页面有悬浮按钮时传避让高度，最后一行能滚到按钮上方
 * @param errorText 探源失败原因：没有选集且非加载中时显示空态与重试入口
 * @param onRetry 空态里的「重试」动作
 */
@Composable
internal fun PlayerEpisodeContent(
    episodes: List<EpisodeItem>,
    isLoading: Boolean,
    selectedEpisodeId: String?,
    order: EpisodeOrder,
    onOrderToggle: () -> Unit,
    onEpisodeClick: (EpisodeItem) -> Unit,
    gridState: LazyGridState = rememberLazyGridState(),
    bottomContentPadding: Dp = Theme.spacing.lg,
    errorText: String? = null,
    onRetry: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        if (isLoading) {
            SkeletonGroup {
                EpisodeHeaderSkeleton()
                EpisodeGridSkeleton(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }
        } else if (episodes.isEmpty() && errorText != null) {
            EmptyState(
                text = errorText,
                actionText = "重试",
                onAction = onRetry,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val sortedEpisodes = remember(episodes, order) {
                if (order == EpisodeOrder.Ascending) {
                    episodes.sortedBy { it.number }
                } else {
                    episodes.sortedByDescending { it.number }
                }
            }
            EpisodeHeader(
                episodeCount = episodes.size,
                order = order,
                onOrderToggle = onOrderToggle,
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = EpisodeCardMinWidth),
                state = gridState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = episodeGridPadding(bottom = bottomContentPadding),
                horizontalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
            ) {
                items(sortedEpisodes, key = { it.id }) { episode ->
                    EpisodeCard(
                        episode = episode,
                        isSelected = episode.id == selectedEpisodeId,
                        onClick = { onEpisodeClick(episode) },
                    )
                }
            }
        }
    }
}

/** 头部行内边距：真实头部与骨架共用同一份，切换时不跳 */
@Composable
private fun episodeHeaderPadding(): PaddingValues = PaddingValues(
    start = Theme.spacing.lg,
    end = Theme.spacing.lg,
    top = Theme.spacing.md,
    bottom = Theme.spacing.xs,
)

/** 网格内边距：真实网格与骨架共用同一份，切换时列宽、起点都不动；底部按调用方避让悬浮栏 */
@Composable
private fun episodeGridPadding(bottom: Dp = Theme.spacing.lg): PaddingValues = PaddingValues(
    start = Theme.spacing.lg,
    end = Theme.spacing.lg,
    top = Theme.spacing.sm,
    bottom = bottom,
)

/**
 * 头部集数胶囊的高度：文字行实测高度 + 上下默认内边距（[Theme.spacing.sm]）。
 * 排序图标胶囊按这个高度反算上下内边距，两枚胶囊才能等高（随字体缩放一起变）。
 */
@Composable
private fun rememberHeaderTagHeight(): Dp {
    val textStyle = MaterialTheme.typography.labelLarge
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val verticalPadding = Theme.spacing.sm
    return remember(textStyle, density, verticalPadding) {
        val textHeight = with(density) {
            measurer.measure("共 0 集", textStyle, maxLines = 1, softWrap = false).size.height.toDp()
        }
        textHeight + verticalPadding * 2
    }
}

/** 头部：左「共 N 集」Tag（数字主题色）+ 右排序胶囊（Tag 包排序图标），两侧与网格同边对齐。 */
@Composable
private fun EpisodeHeader(
    episodeCount: Int,
    order: EpisodeOrder,
    onOrderToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ascending = order == EpisodeOrder.Ascending
    val rotation by animateFloatAsState(
        targetValue = if (ascending) 0f else 180f,
        animationSpec = tween(durationMillis = Theme.motion.quickMs),
        label = "episode-sort-rotation",
    )
    val toast = LocalToastState.current
    val numberColor = MaterialTheme.colorScheme.primary
    val countLabel = remember(episodeCount, numberColor) {
        buildAnnotatedString {
            append("共 ")
            withStyle(SpanStyle(color = numberColor)) { append(episodeCount.toString()) }
            append(" 集")
        }
    }
    // 排序按钮是正圆、直径与左侧集数 Tag 等高：集数胶囊高度实测得出
    val tagHeight = rememberHeaderTagHeight()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(episodeHeaderPadding()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tag(text = countLabel)
        Spacer(Modifier.weight(1f))
        // 排序按钮：纯图标圆形淡主题色按钮；图标随方向翻转 180°
        IconButton(
            contentDescription = if (ascending) "正序，点击切换为倒序" else "倒序，点击切换为正序",
            onClick = {
                onOrderToggle()
                // 提示切换后的方向：当前正序 → 切完是倒序，反之亦然
                toast.show(if (ascending) "已切换为倒序" else "已切换为正序")
            },
            size = tagHeight,
        ) {
            MikomiIcon(
                source = IconSource.Sort,
                contentDescription = null,
                modifier = Modifier.rotate(rotation),
                size = IconSize.Medium,
            )
        }
    }
}

/** 头部骨架：两枚与真实 Tag 同规格的占位胶囊（位置对调：左集数、右排序；高与真实胶囊一致）。 */
@Composable
private fun EpisodeHeaderSkeleton(modifier: Modifier = Modifier) {
    val shape = MaterialTheme.shapes.small
    val chipHeight = rememberHeaderTagHeight()
    // 排序胶囊为正圆：宽 = 高 = 集数胶囊高度
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(episodeHeaderPadding()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Skeleton(
            modifier = Modifier.size(width = CountTagSkeletonWidth, height = chipHeight),
            shape = shape,
        )
        Spacer(Modifier.weight(1f))
        Skeleton(
            modifier = Modifier.size(chipHeight),
            shape = CircleShape,
        )
    }
}

/**
 * 选集骨架网格：与真实网格同一套列数、间距、内边距与卡高，只把内容换成扫光块。
 * `userScrollEnabled = false`：底下没有内容，能拖只会拖出一片空白。
 */
@Composable
private fun EpisodeGridSkeleton(modifier: Modifier = Modifier) {
    val shape = MaterialTheme.shapes.medium
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = EpisodeCardMinWidth),
        modifier = modifier,
        userScrollEnabled = false,
        contentPadding = episodeGridPadding(),
        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
    ) {
        items(count = EpisodeSkeletonCount) {
            Skeleton(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(EpisodeCardHeight),
                shape = shape,
            )
        }
    }
}

/**
 * 单张选集卡片：主行「第 N 集」+ 副行这一集的标题（可空）。
 *
 * 副行固定占位、集号固定左对齐：小标题异步到达时只淡入，不改变集号的水平与垂直位置。
 * 选中态：主题色描边 + 主行主题色；同时把 `selected` 语义挂上，读屏能报当前集。
 */
@Composable
private fun EpisodeCard(
    episode: EpisodeItem,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val titleColor by animateColorAsState(
        targetValue = if (isSelected) scheme.primary else scheme.onSurface,
        animationSpec = tween(durationMillis = Theme.motion.quickMs),
        label = "episode-card-title",
    )
    val episodeTitle = episode.title?.takeIf { it.isNotBlank() }
    // 小标题是异步补上的附加信息：副行始终预留固定高度，小标题到达只淡入，集号位置不随有无标题跳动
    val subtitleHeight = with(LocalDensity.current) {
        MaterialTheme.typography.labelSmall.lineHeight.toDp()
    }
    val subtitleAlpha = animateFloatAsState(
        targetValue = if (episodeTitle != null) 1f else 0f,
        animationSpec = tween(durationMillis = Theme.motion.quickMs),
        label = "episode-card-subtitle",
    )

    Container(
        modifier = modifier
            .fillMaxWidth()
            .height(EpisodeCardHeight)
            .then(
                if (isSelected) {
                    Modifier.border(SelectedBorderWidth, scheme.primary, shape)
                } else {
                    Modifier
                },
            )
            .semantics { selected = isSelected },
        shape = shape,
        contentPadding = PaddingValues(horizontal = Theme.spacing.md, vertical = Theme.spacing.sm),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = "第${episode.number}集",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextScrolling(
                text = episodeTitle.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = Theme.spacing.xxs)
                    .height(subtitleHeight)
                    .graphicsLayer { alpha = subtitleAlpha.value },
            )
        }
    }
}
