package com.liomix.mikomi.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.liomix.mikomi.core.component.Button
import com.liomix.mikomi.core.component.EmptyState
import com.liomix.mikomi.core.component.Loading
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.core.layout.shell.BlurredTopBar
import com.liomix.mikomi.core.layout.shell.LocalBottomBarInset
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.feature.home.shared.HomeAction
import com.liomix.mikomi.feature.home.shared.HomeActionBar
import com.liomix.mikomi.feature.home.shared.HomeCarousel
import com.liomix.mikomi.feature.home.shared.HomeCarouselDefaults
import com.liomix.mikomi.feature.home.shared.HomeTopBar
import com.liomix.mikomi.feature.home.shared.HomeTopBarDefaults

/** 网格里头部那一段的稳定 key，也用来判断轮播是否还在视口里 */
private const val HeaderKey = "home-header"
private const val PosterContentType = "poster"

/** 海报网格最小列宽：手机竖屏约 3 列，宽屏自动增加列数 */
private val PosterMinWidth = 100.dp

/** 海报封面宽高比，固定比例不先测再定尺寸 */
private const val PosterAspectRatio = 2f / 3f

/** 轮播最多放几部：头图是「几张背景画」，不是能一路滑到底的长列表 */
private const val CarouselSize = 5

/** 顶栏底色在快捷栏靠上来之前多远开始补，留一段提前量，滚到底时已经补满 */
private val TopBarScrimLead = 40.dp

/** 操作栏折叠行程，约一个栏高：折完刚好滚进顶栏背景里 */
private val ActionBarFoldDistance = 60.dp

/** 列表末尾与悬浮底栏之间的呼吸 */
private val ContentBottomGap = 24.dp

/**
 * 网格内容边距，以及沉浸式头图的出血量。
 *
 * 三者必须同源：头图要向屏幕两侧铺满、顶到状态栏后面，就必须知道内容列离边缘有多远；
 * 分开各算一遍，头图迟早和网格错开几个像素。
 */
@Immutable
private data class HomeChrome(
    /** 网格内容的边距（上边距为 0：头图顶到屏幕顶端，顶栏是浮层） */
    val padding: PaddingValues,
    /** 内容列与屏幕左右边缘的距离 —— 头图按它向两侧出血 */
    val start: Dp,
    val end: Dp,
    /** 内容列与屏幕顶部的距离（状态栏 + 一点呼吸）—— 头图按它向上加高 */
    val top: Dp,
)

/**
 * 首页：一个网格承载「轮播 + 操作栏 + 海报墙」。
 *
 * 整屏页，不走 `BaseScreen`：内容从 y = 0 铺到屏幕顶端，轮播是网格的第 0 项（整行），
 * 顶栏是固定 overlay，压在网格上方，随滚动由透明渐变到毛玻璃（`barAlpha` 逐帧喂给 `BlurredTopBar`）。
 * 状态栏与底部底栏的留白不在宿主，由本页与网格自己认。
 *
 * 滚动曲线只从 `gridState` 读位置，不读布局信息，避免「读布局 → 改高度 → 再布局」的循环；
 * 顶栏底色与操作栏折叠是两条独立的 `State`，只让各自的小节点跟着重组。
 *
 * 搜索页与三个快捷入口的目标页还没做，回调暂时留空；数据来自 `HomeViewModel`（OfflineFirst，Room 是单一事实源）。
 */
@Composable
fun HomeScreen(
    onAnimeClick: (String) -> Unit,
    onPlayEpisode: (animeId: String, episodeId: String) -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigationBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val start = safeInsets.calculateStartPadding(layoutDirection) + Theme.spacing.lg
    val end = safeInsets.calculateEndPadding(layoutDirection) + Theme.spacing.lg
    val top = statusBarTop + Theme.spacing.xs
    val bottom = LocalBottomBarInset.current + navigationBarBottom + ContentBottomGap
    val scrimTail = HomeTopBarDefaults.ScrimTail
    val chrome = remember(start, end, top, bottom) {
        HomeChrome(
            padding = PaddingValues(start = start, end = end, top = 0.dp, bottom = bottom),
            start = start,
            end = end,
            top = top,
        )
    }

    val heroHeight = HomeCarouselDefaults.Height + chrome.top
    val topBarBottom = chrome.top + HomeTopBarDefaults.Height

    // 顶栏底色进度：0 = 浮在轮播上全透明，1 = 压在页面底色上补满。
    // 操作栏顶边从「顶栏底 + 提前量」滑到「顶栏底」时补满，早于它撞上顶栏。
    val topBarSolid = remember(gridState, density, topBarBottom, heroHeight) {
        derivedStateOf {
            val actionsTop = actionBarTop(gridState, density, heroHeight)
            val bottomPx = with(density) { topBarBottom.toPx() }
            val leadPx = with(density) { TopBarScrimLead.toPx() }
            ((bottomPx + leadPx - actionsTop) / leadPx).coerceIn(0f, 1f)
        }
    }
    // 操作栏折叠进度：从「毛玻璃底边（含尾巴）下方一个栏高」压到紧贴底边，
    // 整个压缩过程都发生在顶栏背景之上，栏顶不会滑进去被盖住
    val actionBarFold = remember(gridState, density, topBarBottom, heroHeight, scrimTail) {
        derivedStateOf {
            val actionsTop = actionBarTop(gridState, density, heroHeight)
            val distancePx = with(density) { ActionBarFoldDistance.toPx() }
            val foldStart = with(density) { (topBarBottom + scrimTail).toPx() } + distancePx
            ((foldStart - actionsTop) / distancePx).coerceIn(0f, 1f)
        }
    }
    // 轮播滚出视口后停止自动翻页：不切图、不请求、不解码
    val carouselVisible by remember(gridState) {
        derivedStateOf {
            gridState.layoutInfo.visibleItemsInfo.any { it.key == HeaderKey }
        }
    }

    val hasHero = state.trending.isNotEmpty()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Theme.layer.base),
    ) {
        BlurredTopBar(
            modifier = Modifier.fillMaxSize(),
            // 参考首页口径：12dp 模糊、整块硬边玻璃，不做底边渐隐（否则边缘是一片雾状渐变）
            blurRadius = 12.dp,
            fadeBottom = false,
            // 头图型的页面：内容从 y = 0 开始，顶栏是浮在上面的一层，不需要让位
            reserveSpace = false,
            barAlpha = { if (hasHero) topBarSolid.value else 1f },
            bar = {
                HomeTopBarHost(
                    solid = topBarSolid,
                    hasHero = hasHero,
                    onProfileClick = onProfileClick,
                )
            },
        ) {
            when {
                hasHero -> HomeGrid(
                    state = state,
                    chrome = chrome,
                    gridState = gridState,
                    carouselVisible = carouselVisible,
                    actionBarFold = actionBarFold,
                    onAnimeClick = onAnimeClick,
                    onActionClick = {},
                    modifier = Modifier.fillMaxSize(),
                )

                state.isRefreshing -> Loading(modifier = Modifier.fillMaxSize())

                else -> EmptyState(
                    title = state.errorMessage ?: "暂时没有内容",
                    description = if (state.errorMessage != null) "刷新一下试试" else null,
                    action = if (state.errorMessage != null) {
                        { Button(text = "重试", onClick = viewModel::refresh) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/**
 * 顶栏宿主：单独一个组合作用域读 `solid.value`，滚动到顶栏变实的那一小段只重组这里，
 * 不带着整页与网格一起重组。
 */
@Composable
private fun HomeTopBarHost(
    solid: State<Float>,
    hasHero: Boolean,
    onProfileClick: () -> Unit,
) {
    HomeTopBar(
        onSearchClick = {},
        onProfileClick = onProfileClick,
        solid = if (hasHero) solid.value else 1f,
    )
}

@Composable
private fun HomeGrid(
    state: HomeUiState,
    chrome: HomeChrome,
    gridState: LazyGridState,
    carouselVisible: Boolean,
    actionBarFold: State<Float>,
    onAnimeClick: (String) -> Unit,
    onActionClick: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(PosterMinWidth),
        modifier = modifier,
        contentPadding = chrome.padding,
        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.md),
    ) {
        // 轮播与操作栏合成一项，中间不留网格间距：轮播底边已经淡出成页面底色，再隔一行是双重分隔
        item(key = HeaderKey, span = { GridItemSpan(maxLineSpan) }) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .bleedToEdge(start = chrome.start, end = chrome.end)
                        .fillMaxWidth()
                        .height(HomeCarouselDefaults.Height + chrome.top),
                ) {
                    HomeCarousel(
                        items = state.trending.take(CarouselSize),
                        onAnimeClick = onAnimeClick,
                        height = HomeCarouselDefaults.Height + chrome.top,
                        autoPlay = carouselVisible,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                FoldingActionBar(
                    fold = actionBarFold,
                    onActionClick = onActionClick,
                )
            }
        }

        items(
            items = state.trending,
            key = { it.id },
            contentType = { PosterContentType },
        ) { anime ->
            PosterCard(
                anime = anime,
                onClick = { onAnimeClick(anime.id) },
            )
        }
    }
}

/** 单独的作用域读折叠进度：滚动时只重组操作栏，不带动轮播与网格 */
@Composable
private fun FoldingActionBar(
    fold: State<Float>,
    onActionClick: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    HomeActionBar(
        onActionClick = onActionClick,
        collapse = fold.value,
        modifier = modifier,
    )
}

/** 海报卡：竖版封面 + 单行标题。只在本页用，暂不下沉到业务通用层 */
@Composable
private fun PosterCard(
    anime: Anime,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier = modifier
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        AsyncImage(
            // 没有封面 URL 时退回本地模拟封面，接真实数据后可去掉这层兜底
            model = anime.coverUrl ?: anime.bannerUrl ?: R.drawable.profile_avatar,
            // 下面的标题就是它的名字，读屏读一次
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(PosterAspectRatio)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clip(shape),
        )
        Spacer(Modifier.height(Theme.spacing.xs))
        Text(
            text = anime.title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 操作栏顶边此刻在视口中的 y（px）。
 *
 * 轮播与操作栏是网格的第 0 项，所以「滚过了多少」就是操作栏顶边被推上去多少 ——
 * 不必去查这一项的布局信息，也就不会出现「读布局 → 改高度 → 布局又变」的循环。
 * 第 0 项滚出视口后返回一个足够小的值，两条曲线自然都停在终点。
 */
private fun actionBarTop(
    gridState: LazyGridState,
    density: Density,
    heroHeight: Dp,
): Float {
    val scroll = if (gridState.firstVisibleItemIndex == 0) {
        gridState.firstVisibleItemScrollOffset
    } else {
        Int.MAX_VALUE / 4
    }
    return with(density) { heroHeight.toPx() } - scroll
}

/**
 * 让网格里的一格向外出血：测量时把约束放宽 [start] + [end]，绘制时向左偏移。
 *
 * `LazyGrid` 的一格拿到的宽度是内容列宽，靠 `padding` 补不回来；放宽后子项画到内容列之外，
 * 而它占位仍是原来的宽高，下方内容不会跟着移动。
 */
private fun Modifier.bleedToEdge(start: Dp, end: Dp): Modifier = layout { measurable, constraints ->
    val startPx = start.roundToPx()
    val endPx = end.roundToPx()
    val widened = constraints.copy(
        minWidth = maxOf(constraints.minWidth + startPx + endPx, 0),
        maxWidth = constraints.maxWidth + startPx + endPx,
    )
    val placeable = measurable.measure(widened)
    layout(placeable.width - startPx - endPx, placeable.height) {
        placeable.place(-startPx, 0)
    }
}
