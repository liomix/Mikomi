package com.liomix.mikomi.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.component.Loading
import com.liomix.mikomi.core.component.Refresh
import com.liomix.mikomi.core.component.rememberRefreshState
import com.liomix.mikomi.core.component.SkeletonGroup
import com.liomix.mikomi.core.component.prefetchImages
import com.liomix.mikomi.core.component.rememberRegionEnter
import com.liomix.mikomi.core.component.staggeredReveal
import com.liomix.mikomi.core.componentpro.AnimeCardDefaults
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.core.layout.GridLayout
import com.liomix.mikomi.core.layout.shell.BlurredTopBar
import com.liomix.mikomi.core.layout.shell.LocalBottomBarInset
import com.liomix.mikomi.core.model.AnimePreview
import com.liomix.mikomi.core.model.CoverShape
import com.liomix.mikomi.core.model.toPreview
import com.liomix.mikomi.feature.home.shared.HomeAction
import com.liomix.mikomi.feature.home.shared.HomeActionBar
import com.liomix.mikomi.feature.home.shared.HomeCarousel
import com.liomix.mikomi.feature.home.shared.HomeCarouselDefaults
import com.liomix.mikomi.feature.home.shared.HomeAniSection
import com.liomix.mikomi.feature.home.shared.HomeAniSectionDefaults
import com.liomix.mikomi.feature.home.shared.HomeAniSectionSkeleton
import com.liomix.mikomi.feature.home.shared.HomeTopBar
import com.liomix.mikomi.feature.home.shared.HomeTopBarDefaults
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged

/** 网格里头部那一段的稳定 key */
private const val HeaderKey = "home-header"

/** 页尾加载更多那一格的稳定 key */
private const val LoadMoreKey = "home-load-more"

/** 离末尾还剩多少个条目时开始预取下一页（手机 3 列约两行，滚到底前新页已经起步） */
private const val LoadMorePrefetchItems = 6

/** 页尾加载动画边长：比整屏加载小一档，只占一行尾巴 */
private val LoadMoreIndicatorSize = 40.dp

/**
 * 封面预取窗口：已露出视口之后再往前备多少张（约 1~2 屏）。
 * 不一次铺满整个列表 —— 冷启动时几十张封面同时解码会和首轮滑动抢资源。
 */
private const val PrefetchAheadCount = 12

/**
 * 顶栏过渡距离：操作栏顶边离毛玻璃底边这么远时开始起雾、显控件与收缩。
 * 80dp 让缩放分摊到更长的滚动行程里，不会一滑就收没。
 */
private val TopBarTransitionDistance = 80.dp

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
 * 首页：整屏页，不走 `BaseLayout`。**所有编排都在这里**：
 * 顶栏浮层、轮播、操作栏、动漫区（`HomeAniSection`）、加载与空态。
 *
 * 轮播与操作栏是常驻头部：轮播无数据时在原位显示加载动画，高度始终不变；
 * 骨架屏只作用于动漫区那一段，不设空状态，空列表就一直保持加载态。
 *
 * 内容从 y = 0 铺到屏幕顶端，轮播是网格第 0 项；顶栏是固定 overlay，压在内容上方，
 * 随滚动由透明渐变到毛玻璃（`barAlpha` 逐帧喂给 `BlurredTopBar`）。
 * 状态栏与底部底栏的留白由本页与网格自己认。
 *
 * 滚动曲线只从 `gridState` 读位置，不读布局信息，避免「读布局 → 改高度 → 再布局」；
 * 顶栏底色、顶栏控件显隐与操作栏折叠共用同一条进度：顶栏只在绘制阶段读，
 * 操作栏只在布局 / 绘制阶段读，滚动时整页不重组。
 *
 * 动漫区是增量分页：接近末尾时预取下一页并在页尾显示加载动画，已到末页（`endReached`）就不再触发。
 *
 * 搜索页与三个快捷入口的目标页还没做，回调暂时留空；轮播与动漫区在 `HomeViewModel` 里各走各的仓库，
 * 都在这里统一编排进网格。
 */
@Composable
fun HomeScreen(
    onAnimeClick: (AnimePreview) -> Unit,
    onPlayEpisode: (animeId: String, episodeId: String) -> Unit,
    onProfileClick: () -> Unit,
    onSearchClick: () -> Unit,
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

    // 头部常驻：轮播与操作栏一直占位，高度不随加载/空态改变。
    // 轮播按 24:19 由屏幕宽度推出高度（与 HomeCarousel 内部同一比例），滚动曲线用同一个值
    val heroHeight = HomeCarouselDefaults.heightFor(LocalConfiguration.current.screenWidthDp.dp)
    val topBarBottom = chrome.top + HomeTopBarDefaults.Height

    // 顶栏玻璃进度：0 = 浮在轮播上全透明，1 = 压在页面底色上补满。
    // 终点挂在实际毛玻璃底边（含顶部控件的 ScrimTail）：操作栏顶边从「玻璃底边 + 提前量」
    // 滑到「玻璃底边」时补满，此时正好碰到毛玻璃下沿、还没被盖住。
    val topBarSolid = remember(gridState, density, topBarBottom, scrimTail, heroHeight) {
        derivedStateOf {
            val actionsTop = actionBarTop(gridState, density, heroHeight)
            val glassBottomPx = with(density) { (topBarBottom + scrimTail).toPx() }
            val leadPx = with(density) { TopBarTransitionDistance.toPx() }
            ((glassBottomPx + leadPx - actionsTop) / leadPx).coerceIn(0f, 1f)
        }
    }
    // 网格第 0 项就是轮播 + 操作栏：首项不可见时轮播已滚出视口，停止自动翻页
    val carouselVisible by remember(gridState) {
        derivedStateOf { gridState.firstVisibleItemIndex == 0 }
    }
    // 网格首次从无数据到有数据时播放一次顺序入场：只播放这一次，分页追加、下拉刷新、
    // 滚动回来都不重播；整组共用这一个进度（0..1 线性），逐项进度在 graphicsLayer 里自行换算
    val gridEnter = rememberRegionEnter(ready = state.trending.isNotEmpty())

    // 封面预取：卡片实际测到的列宽（px），覆盖盒子的高度由 2:3 比例推出；
    // 尺寸与 Image 布局约束一致，内存缓存键才会命中，滚动露新行时不再卡在首轮解码。
    // 按视口末尾滚动窗口只备前方一小段（低优先级），冷启动时不全量解码拖慢首轮滑动。
    val context = LocalContext.current
    var posterWidthPx by remember { mutableIntStateOf(0) }
    val prefetched = remember(posterWidthPx) { mutableSetOf<String>() }
    val coverUrls = remember(state.trending) {
        state.trending.mapNotNull { it.coverUrl ?: it.bannerUrl }
    }
    LaunchedEffect(gridState, posterWidthPx, coverUrls) {
        if (posterWidthPx <= 0 || coverUrls.isEmpty()) return@LaunchedEffect
        val posterHeightPx = (posterWidthPx / AnimeCardDefaults.CoverAspectRatio).roundToInt()
        // 让首屏先组合并发起自己那几张的请求、完成首次布局，再从视口末尾往前备料
        withFrameNanos { }
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .collect { lastVisibleIndex ->
                // 网格第 0 项是轮播+操作栏，动漫条目从 1 开始；已出现的是 0 until lastVisibleIndex 对应的封面
                val visibleCount = lastVisibleIndex.coerceIn(0, coverUrls.size)
                val end = (visibleCount + PrefetchAheadCount).coerceAtMost(coverUrls.size)
                val pending = coverUrls.subList(visibleCount, end).filterNot { it in prefetched }
                if (pending.isEmpty()) return@collect
                prefetched += pending
                prefetchImages(
                    context = context.applicationContext,
                    models = pending,
                    widthPx = posterWidthPx,
                    heightPx = posterHeightPx,
                )
            }
    }

    // 刷新控制器：普通刷新与下拉共用同一道闸门；页面读 isRefreshing 给触底预取让路
    val refreshState = rememberRefreshState { viewModel.refresh() }

    // 触底预取：只看网格当前可见到哪一格，距末尾剩 [LoadMorePrefetchItems] 个以内就加载下一页。
    // derivedStateOf 把滚动的逐帧 index 折成一次布尔翻转，滚动时不会带动整页重组。
    val nearEnd by remember(gridState) {
        derivedStateOf {
            val layoutInfo = gridState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            layoutInfo.totalItemsCount > 0 &&
                lastVisible >= layoutInfo.totalItemsCount - LoadMorePrefetchItems
        }
    }
    // 列表长度/末页状态变化后重新判断一次：一页不够铺满或数量少时连续补页，直到末页或离开触底区。
    // 只有网格已经按当前条目数完成排布（totalItemsCount 大于条目数，含头部那格）才触发，
    // 否则追加新页的瞬间会拿上一页/骨架屏的布局数算出「仍然触底」，导致自动连翻多页。
    LaunchedEffect(nearEnd, state.trending.size, state.endReached, refreshState.isRefreshing) {
        if (
            nearEnd &&
            !state.endReached &&
            !refreshState.isRefreshing &&
            state.trending.isNotEmpty() &&
            gridState.layoutInfo.totalItemsCount > state.trending.size
        ) {
            viewModel.loadMore()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Theme.layer.base),
    ) {
        SkeletonGroup {
            Refresh(
                state = refreshState,
                // 指示器让开状态栏，落在安全区下方留一点呼吸；顶栏本身不随下拉变形
                topInset = chrome.top,
                modifier = Modifier.fillMaxSize(),
            ) {
                val stretchModifier = Modifier.pullStretch()
                BlurredTopBar(
                    modifier = Modifier.fillMaxSize(),
                    // 模糊半径跟主题走：设置里的实时毛玻璃 · 磨砂强度
                    // 头图型的页面：内容从 y = 0 开始，顶栏是浮在上面的一层，不需要让位
                    reserveSpace = false,
                    barAlpha = { topBarSolid.value },
                    bar = {
                        HomeTopBar(
                            onSearchClick = onSearchClick,
                            onProfileClick = onProfileClick,
                            solid = { topBarSolid.value },
                            showControlsOnScroll = state.showTopBarControlsOnScroll,
                        )
                    },
                ) {
                    GridLayout(
                        columns = GridCells.Adaptive(HomeAniSectionDefaults.MinPosterWidth),
                        // 下拉时整列（轮播 / 操作栏 / 海报）一起从顶部被拽长；顶栏是浮层不参与
                        modifier = Modifier
                            .fillMaxSize()
                            .then(stretchModifier),
                        state = gridState,
                        contentPadding = chrome.padding,
                    ) {
                        // 轮播与操作栏合成一项，中间不留网格间距：轮播底边已经淡出成页面底色，再隔一行是双重分隔
                        item(key = HeaderKey, span = { GridItemSpan(maxLineSpan) }) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    modifier = Modifier
                                        .bleedToEdge(start = chrome.start, end = chrome.end)
                                        .fillMaxWidth(),
                                ) {
                                    HomeCarousel(
                                        items = state.carousel,
                                        onAnimeClick = { carousel ->
                                            // 轮播是宽幅运营图（24:19）：封面形态显式声明为 Wide，
                                            // 详情端据此走边界飞行，而不是把宽图硬缩进 2:3 封面框
                                            onAnimeClick(
                                                AnimePreview(
                                                    animeId = carousel.animeId,
                                                    title = carousel.title,
                                                    bannerUrl = carousel.imageUrl,
                                                    coverShape = CoverShape.Wide,
                                                ),
                                            )
                                        },
                                        autoPlay = carouselVisible,
                                        showTitle = !state.hideCarouselTitle,
                                    )
                                }
                                // 操作栏与顶栏玻璃、顶栏控件共用同一条进度：顶栏起雾时开始收，
                                // 贴到毛玻璃下沿时收完，三件事同步落点，不会先缩栏再出顶栏
                                FoldingActionBar(
                                    fold = topBarSolid,
                                    onActionClick = {},
                                )
                            }
                        }
                        // 骨架只作用于动漫区：首次无数据或正在刷新（无论下拉还是普通刷新）
                        // 都用骨架占住，不让旧列表冒充这次刷新的结果；刷新完再换成新数据
                        if (state.trending.isEmpty() || refreshState.isRefreshing) {
                            HomeAniSectionSkeleton()
                        } else {
                            HomeAniSection(
                                items = state.trending,
                                // 网格卡片是竖版海报（2:3）：封面形态走默认的 Poster
                                onAnimeClick = { anime -> onAnimeClick(anime.toPreview()) },
                                cardModifier = { index ->
                                    // 卡片宽度就是网格列宽：记下来给封面预取算目标尺寸；
                                    // 入场播完后修饰符自动摘掉 graphicsLayer，不常驻图层节点
                                    Modifier
                                        .staggeredReveal(index = index, enter = gridEnter)
                                        .onSizeChanged { posterWidthPx = it.width }
                                },
                            )
                            if (state.isLoadingMore) {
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
                }
            }
        }
    }
}

/**
 * 折叠进度以 lambda 传给操作栏与顶栏：只在各自的布局 / 绘制阶段读，滚动时不触发重组
 */
@Composable
private fun FoldingActionBar(
    fold: State<Float>,
    onActionClick: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    HomeActionBar(
        onActionClick = onActionClick,
        collapse = { fold.value },
        modifier = modifier,
    )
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
