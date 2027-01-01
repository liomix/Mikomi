package com.liomix.mikomi.feature.search.result

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.component.EmptyState
import com.liomix.mikomi.core.component.Loading
import com.liomix.mikomi.core.component.rememberRegionEnterState
import com.liomix.mikomi.core.component.staggeredReveal
import com.liomix.mikomi.core.componentpro.AnimeCard
import com.liomix.mikomi.core.componentpro.AnimeCardSkeleton
import com.liomix.mikomi.core.layout.GridLayout
import com.liomix.mikomi.core.layout.shell.BlurredTopBar
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.AnimePreview
import com.liomix.mikomi.core.model.toPreview
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.feature.search.shared.SearchSuggestionList
import com.liomix.mikomi.feature.search.shared.SearchTopBar

/** 搜索结果网格的固定规格：与首页动漫区同一档海报宽度、列数、间距与入场节奏 */
private val ResultCoverMinWidth = 100.dp
private const val ResultSkeletonCount = 12
private const val CoverContentType = "cover"
private const val SkeletonContentType = "cover-skeleton"
private const val LoadMoreKey = "search-result-load-more"
private val LoadMoreIndicatorSize = 40.dp

/** 离末尾还剩多少个条目（手机 3 列约两行）时预取下一页 */
private const val LoadMorePrefetchItems = 6

/**
 * 搜索结果页：搜索页的二级页面。
 *
 * - 顶栏与搜索页共用 [SearchTopBar]，只多一枚左侧返回按钮；清除键（X）在这里是「放弃本次检索」——
 *   收掉键盘并退回一级搜索页（一级页此时是空输入 + 历史）；
 * - **输入框里改了词就出搜索建议**（与搜索页同一套建议样式与高亮）：只要输入框内容非空、
 *   又不同于当前结果对应的检索词，内容区就让位给建议列表；点建议或按「搜索」把新词交给结果页重搜；
 *   输入框改回原词 / 清空后收起建议、回到结果；
 * - 不再有统计/排序头：顶栏下面直接是结果网格；结果固定按首播年份从新到旧排
 *   （没有首播年份的排在末尾）；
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
    onAnimeClick: (AnimePreview) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchResultViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val suggestionsLoading by viewModel.suggestionsLoading.collectAsStateWithLifecycle()
    val queryState = rememberTextFieldState(initialText = query)
    val typed by remember { derivedStateOf { queryState.text.toString() } }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(query) {
        val keyword = query.trim()
        if (queryState.text.toString() != keyword) {
            queryState.setTextAndPlaceCursorAtEnd(keyword)
        }
        viewModel.load(keyword)
    }

    // 正在输入 = 框里有字、且不同于当前结果对应的检索词：
    // 输入即出建议（与搜索页同一套加载器），否则（刚进来 / 改回当前词 / 清空）收起建议显示结果
    val editing = state.query.isNotBlank() && typed.isNotBlank() && typed.trim() != state.query
    LaunchedEffect(typed, state.query) {
        if (editing) {
            viewModel.onQueryChange(typed)
        } else {
            viewModel.clearSuggestions()
        }
    }

    val submit: (String) -> Unit = { raw ->
        val keyword = raw.trim()
        if (keyword.isNotEmpty()) {
            // 框里先显示最终词并收起建议，再让导航带着新词去更新结果页
            queryState.setTextAndPlaceCursorAtEnd(keyword)
            viewModel.clearSuggestions()
            onSearch(keyword)
        }
    }

    // 固定按首播年份从新到旧排；没有首播年份的条目统一排在末尾，不插到有年份的中间
    val sortedItems = remember(state.items) {
        state.items.sortedWith(compareByDescending<Anime> { it.releaseYear ?: Int.MIN_VALUE })
    }

    BlurredTopBar(
        modifier = modifier.fillMaxSize(),
        barAlpha = { 1f },
        bar = {
            SearchTopBar(
                state = queryState,
                onSearch = { submit(queryState.text.toString()) },
                onBack = onBack,
                // 结果页的清除键 = 放弃本次检索：收键盘 + 退回一级搜索页（那边已经是空输入 + 历史）
                onClear = {
                    keyboard?.hide()
                    onBack()
                },
            )
        },
    ) { barHeight ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Theme.layer.base)
                // 内容从屏幕顶开始排，顶栏高度交给各内容块自己让（滚动容器放进内容上边距），
                // 滚动时内容从顶栏玻璃下面穿过、被真实模糊；左右与底避让页面安全区（玻璃与状态栏由宿主统一管）
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                    ),
                ),
        ) {
            when {
                editing -> SearchSuggestionList(
                    suggestions = suggestions,
                    isLoading = suggestionsLoading,
                    query = typed,
                    onSuggestionClick = { keyword -> submit(keyword) },
                    modifier = Modifier.fillMaxSize(),
                    topInset = barHeight,
                )
                state.isLoading -> ResultSkeleton(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = barHeight),
                )
                state.errorMessage != null -> EmptyState(
                    text = "搜索失败",
                    actionText = "重试",
                    onAction = viewModel::retry,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = barHeight),
                )
                state.items.isEmpty() -> EmptyState(
                    text = "没有找到相关动漫",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = barHeight),
                )
                else -> ResultGrid(
                    items = sortedItems,
                    isLoadingMore = state.isLoadingMore,
                    endReached = state.endReached,
                    onAnimeClick = onAnimeClick,
                    onLoadMore = viewModel::loadMore,
                    modifier = Modifier.fillMaxSize(),
                    topInset = barHeight,
                )
            }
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
    onAnimeClick: (AnimePreview) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
) {
    val gridState = rememberLazyGridState()
    val gridEnter = rememberRegionEnterState(ready = items.isNotEmpty())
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
        columns = GridCells.Adaptive(minSize = ResultCoverMinWidth),
        state = gridState,
        modifier = modifier,
        // 顶栏高度进内容上边距：首行让到顶栏之下，滚动时网格从顶栏玻璃下面穿过
        contentPadding = PaddingValues(
            start = Theme.spacing.lg,
            end = Theme.spacing.lg,
            top = topInset + Theme.spacing.xs,
            bottom = Theme.spacing.lg,
        ),
        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.md),
    ) {
        itemsIndexed(
            items = items,
            key = { _, anime -> anime.id },
            contentType = { _, _ -> CoverContentType },
        ) { index, anime ->
            AnimeCard(
                anime = anime,
                onClick = { onAnimeClick(anime.toPreview()) },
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
        columns = GridCells.Adaptive(minSize = ResultCoverMinWidth),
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
