package com.liomix.mikomi.feature.search.result

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.component.EmptyState
import com.liomix.mikomi.core.component.IconButton
import com.liomix.mikomi.core.component.Loading
import com.liomix.mikomi.core.component.LocalToastState
import com.liomix.mikomi.core.component.rememberRegionEnter
import com.liomix.mikomi.core.component.staggeredReveal
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.componentpro.AnimeCard
import com.liomix.mikomi.core.componentpro.AnimeCardSkeleton
import com.liomix.mikomi.core.layout.GridLayout
import com.liomix.mikomi.core.layout.shell.BlurredTopBar
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.feature.search.shared.SearchTopBar

/** 搜索结果网格的固定规格：与首页动漫区同一档海报宽度、列数、间距与入场节奏 */
private val ResultPosterMinWidth = 100.dp
private const val ResultSkeletonCount = 12
private const val PosterContentType = "poster"
private const val SkeletonContentType = "poster-skeleton"
private const val LoadMoreKey = "search-result-load-more"
private val LoadMoreIndicatorSize = 40.dp

/** 离末尾还剩多少个条目（手机 3 列约两行）时预取下一页 */
private const val LoadMorePrefetchItems = 6

/**
 * 搜索结果页：搜索页的二级页面。
 *
 * - 顶栏与搜索页共用 [SearchTopBar]，只多一枚左侧返回按钮；
 * - 内容头部左侧「共 X 部」，右侧排序按钮按首播年份排：默认最新在前，点一下在最新 / 最早间切换；
 * - 动漫区与首页同款：自适应海报网格（最小列宽 100dp）、[AnimeCard] 卡片、封面骨架网格、
 *   错峰入场与触底分页尾部 loading；点击卡片进入详情。
 *
 * @param query 路由带进来的检索词
 * @param onBack 顶栏返回按钮：pop 回搜索页（搜索页此时是空输入 + 历史的初始态）
 * @param onSearch 在结果页再次提交搜索：导航到新的结果页
 * @param onAnimeClick 点某张动漫卡片
 */
@Composable
fun SearchResultScreen(
    query: String,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onAnimeClick: (Anime) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchResultViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val queryState = rememberTextFieldState(initialText = query)
    val toast = LocalToastState.current

    LaunchedEffect(query) {
        val keyword = query.trim()
        if (queryState.text.toString() != keyword) {
            queryState.setTextAndPlaceCursorAtEnd(keyword)
        }
        viewModel.load(keyword)
    }

    val submit: (String) -> Unit = { raw ->
        val keyword = raw.trim()
        if (keyword.isNotEmpty()) onSearch(keyword)
    }

    // 首播年份排序：默认最新在前；没有首播年份的条目统一排在末尾，不插到有年份的中间
    val sortedItems = remember(state.items, state.newestFirst) {
        if (state.newestFirst) {
            state.items.sortedWith(compareByDescending<Anime> { it.releaseYear ?: Int.MIN_VALUE })
        } else {
            state.items.sortedWith(compareBy<Anime> { it.releaseYear ?: Int.MAX_VALUE })
        }
    }

    BlurredTopBar(
        modifier = modifier.fillMaxSize(),
        barAlpha = { 1f },
        bar = {
            SearchTopBar(
                state = queryState,
                onSearch = { submit(queryState.text.toString()) },
                onBack = onBack,
            )
        },
    ) { barHeight ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Theme.layer.base)
                // 内容从栏底开始；左右与底避让页面安全区（玻璃与状态栏由宿主统一管）
                .padding(top = barHeight)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                    ),
                ),
        ) {
            when {
                state.isLoading -> ResultSkeleton(modifier = Modifier.fillMaxSize())
                state.errorMessage != null -> EmptyState(
                    text = "搜索失败",
                    actionText = "重试",
                    onAction = viewModel::retry,
                    modifier = Modifier.fillMaxSize(),
                )
                state.items.isEmpty() -> EmptyState(
                    text = "没有找到相关动漫",
                    modifier = Modifier.fillMaxSize(),
                )
                else -> Column(modifier = Modifier.fillMaxSize()) {
                    ResultHeader(
                        total = state.total,
                        newestFirst = state.newestFirst,
                        onSortToggle = {
                            val newestFirst = !state.newestFirst
                            viewModel.toggleSort()
                            toast.show(if (newestFirst) "已切换为最新优先" else "已切换为最早优先")
                        },
                    )
                    ResultGrid(
                        items = sortedItems,
                        isLoadingMore = state.isLoadingMore,
                        endReached = state.endReached,
                        onAnimeClick = onAnimeClick,
                        onLoadMore = viewModel::loadMore,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }
            }
        }
    }
}

/** 结果头部：左「共 X 部」，右首播年份排序圆钮（与首页/剧集网格的排序交互同款，图标随方向翻转） */
@Composable
private fun ResultHeader(
    total: Int,
    newestFirst: Boolean,
    onSortToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rotation by animateFloatAsState(
        targetValue = if (newestFirst) 180f else 0f,
        animationSpec = tween(durationMillis = Theme.motion.quickMs),
        label = "search-result-sort-rotation",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = Theme.spacing.lg,
                end = Theme.spacing.lg,
                top = Theme.spacing.md,
                bottom = Theme.spacing.xs,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "共 $total 部",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            contentDescription = if (newestFirst) {
                "按首播年份从新到旧排序，点击切换为从旧到新"
            } else {
                "按首播年份从旧到新排序，点击切换为从新到旧"
            },
            onClick = onSortToggle,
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

/**
 * 与首页动漫区同规格的网格：自适应海报列、AnimeCard、错峰入场与尾页加载项。
 * 触底预取只看网格可见位置折算成布尔翻转，滚动逐帧不驱动整页重组。
 */
@Composable
private fun ResultGrid(
    items: List<Anime>,
    isLoadingMore: Boolean,
    endReached: Boolean,
    onAnimeClick: (Anime) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gridState = rememberLazyGridState()
    val gridEnter = rememberRegionEnter(ready = items.isNotEmpty())
    val nearEnd by remember(gridState, items.size) {
        derivedStateOf {
            val info = gridState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            info.totalItemsCount >= items.size &&
                lastVisible >= info.totalItemsCount - LoadMorePrefetchItems
        }
    }
    // 不把 isLoadingMore 放进 key：翻页失败时 isLoadingMore 会回到 false，
    // 若由它触发重跑会在页面底部不断重试；下一页成功（items.size 变）或滚动引起 nearEnd 变化时再试
    LaunchedEffect(nearEnd, items.size, endReached) {
        if (nearEnd && !endReached && items.isNotEmpty() && gridState.layoutInfo.totalItemsCount >= items.size) {
            onLoadMore()
        }
    }
    GridLayout(
        columns = GridCells.Adaptive(minSize = ResultPosterMinWidth),
        state = gridState,
        modifier = modifier,
        contentPadding = PaddingValues(
            start = Theme.spacing.lg,
            end = Theme.spacing.lg,
            top = Theme.spacing.xs,
            bottom = Theme.spacing.lg,
        ),
        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.md),
    ) {
        itemsIndexed(
            items = items,
            key = { _, anime -> anime.id },
            contentType = { _, _ -> PosterContentType },
        ) { index, anime ->
            AnimeCard(
                anime = anime,
                onClick = { onAnimeClick(anime) },
                modifier = Modifier.staggeredReveal(index = index, enter = gridEnter),
            )
        }
        if (isLoadingMore) {
            item(key = LoadMoreKey, span = { GridItemSpan(maxLineSpan) }) {
                Loading(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Theme.spacing.md),
                    size = LoadMoreIndicatorSize,
                )
            }
        }
    }
}

/** 首屏加载骨架：与首页海报墙同列宽、同比例的卡片骨架 */
@Composable
private fun ResultSkeleton(modifier: Modifier = Modifier) {
    GridLayout(
        columns = GridCells.Adaptive(minSize = ResultPosterMinWidth),
        modifier = modifier,
        contentPadding = PaddingValues(
            start = Theme.spacing.lg,
            end = Theme.spacing.lg,
            top = Theme.spacing.lg,
            bottom = Theme.spacing.lg,
        ),
        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.md),
    ) {
        items(
            count = ResultSkeletonCount,
            contentType = { SkeletonContentType },
        ) {
            AnimeCardSkeleton()
        }
    }
}
