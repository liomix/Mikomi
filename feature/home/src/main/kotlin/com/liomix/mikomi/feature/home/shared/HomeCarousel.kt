package com.liomix.mikomi.feature.home.shared

import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.liomix.mikomi.core.component.Image
import com.liomix.mikomi.core.component.Loading
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.core.model.Carousel
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** 轮播的固定尺寸 */
object HomeCarouselDefaults {
    /**
     * 头图高度 240dp ≈ 常见手机屏宽的 2/3：够撑起「一张背景画」的存在感，
     * 又不至于把下面的网格挤到一屏之外。调高度只改这里。
     */
    val Height = 240.dp
}

/** 底边收边高度：12dp 配缓入曲线，约等于 32dp 直线的观感，再长会冲淡画面 */
private val BottomFadeHeight = 12.dp

/** 自动翻页间隔：15s 才翻一次，用户多数时间在看下面的网格，翻太勤会把视线一直往回拽 */
private const val AUTO_SCROLL_INTERVAL_MS = 15_000L

/** 相邻页留出的窄边：滑动时能看到下一张，读成「一叠可以滑的图」 */
private const val AdjacentScale = 0.92f
private const val AdjacentAlpha = 0.7f

/**
 * 首页轮播：整张封面铺满，标题直接压在图上，底边渐隐成页面底色。
 *
 * 视觉上只有三件事：图、标题、底边擦除 —— 不压暗画面、不加评分胶囊、不摆指示器
 * （头图就几张，翻页本身看得见）。左右各留 `spacing.md` 页间距，滑动时露出下一张的窄边。
 *
 * 交互：`HorizontalPager` 硬切（snap，无动画无过冲）；自动播放只在 [autoPlay] 为真且多于一张时跑，
 * 规则见 [autoScroll]。页码与内容绑定：换了一组图就重新从第一张开始，不会让当前页码指到另一部番上。
 *
 * 高度由 [height] 决定（默认 [HomeCarouselDefaults.Height]），需要铺到状态栏后面时由调用方加高；
 * 宽度铺满父容器，出血到屏幕两侧由调用方用布局偏移处理 —— 轮播只按拿到的约束画。
 *
 * @param items 轮播项，图取 [Carousel.imageUrl]，标题取 [Carousel.title]
 * @param onAnimeClick 点了某张图，回调它指向的番剧 id（[Carousel.animeId]）
 * @param autoPlay 当前是否允许自动翻页：滚出屏幕后由页面置 false，省掉不可见的切图与解码
 * @param showTitle 是否在图上显示标题（对应设置里的「隐藏标题」取反）；隐藏时仍由图片承担读屏描述
 * @param showLoading 空列表时是否显示 Loading：首页会先等一小段再亮加载态，避免本地缓存
 *   很快到达时先闪一帧骨架/Lottie 再被真实内容整棵替换
 *
 * 没有内容时在原位显示 [Loading]（默认素材 `loading_1.json`）；无论加载还是成功，
 * 容器高度都固定为 [height]，下方内容不会跳动。
 */
@Composable
fun HomeCarousel(
    items: List<Carousel>,
    onAnimeClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = HomeCarouselDefaults.Height,
    autoPlay: Boolean = true,
    showTitle: Boolean = true,
    showLoading: Boolean = true,
) {
    if (items.isEmpty()) {
        // 空列表保持加载态，且占满同一个 height：轮播位置和下方网格不因加载改变高度
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height),
            contentAlignment = Alignment.Center,
        ) {
            // Loading 默认播放 core:component 的 loading_1.json；延迟亮起时这段只是留白占位
            if (showLoading) Loading()
        }
        return
    }

    // 页码与内容绑定：id 序列变了就重建 pager，而不是沿用旧页码
    val ids = items.map { it.id }
    key(ids) {
        val pageCount = Int.MAX_VALUE
        // 无限 pager 从「中段」起步，但中段本身不是逻辑第 0 页：
        // 对齐到 size 的整数倍，取模后首帧恒为第一张
        val startPage = pageCount / 2 / items.size * items.size
        val pagerState = rememberPagerState(
            initialPage = startPage,
            pageCount = { pageCount },
        )

        LaunchedEffect(autoPlay, items.size) {
            if (!autoPlay || items.size <= 1) return@LaunchedEffect
            autoScroll(pagerState)
        }

        HorizontalPager(
            state = pagerState,
            modifier = modifier
                .fillMaxWidth()
                .height(height),
            pageSpacing = Theme.spacing.md,
            // 相邻页预组合一页：滑动时已经是画好的图，而不是刚起请求的空白
            beyondViewportPageCount = 1,
            flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                snapAnimationSpec = snap(),
            ),
        ) { page ->
            val carousel = items[page.mod(items.size)]
            CarouselItem(
                carousel = carousel,
                showTitle = showTitle,
                onClick = { onAnimeClick(carousel.animeId) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .graphicsLayer {
                        // 用 currentPage 而不是 settledPage：拖到一半时缩放就跟手，不会松手才追上
                        val pageOffset = (
                            (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                            ).coerceIn(-1f, 1f)
                        val fraction = 1f - abs(pageOffset)
                        val scale = lerp(AdjacentScale, 1f, fraction)
                        scaleX = scale
                        scaleY = scale
                        alpha = lerp(AdjacentAlpha, 1f, fraction)
                    },
            )
        }
    }
}

/**
 * 自动翻页三条规则：
 * 1. 静止满 [AUTO_SCROLL_INTERVAL_MS] 才翻，翻完重新计时；
 * 2. 计时中用户一碰（`isScrollInProgress` 变真）本轮作废，从松手重新计；
 * 3. 到点时用户还按着，等他松手再翻，而不是放弃这一轮。
 */
private suspend fun autoScroll(pagerState: PagerState) {
    while (true) {
        pagerState.awaitIdle()
        val interrupted = withTimeoutOrNull(AUTO_SCROLL_INTERVAL_MS) {
            snapshotFlow { pagerState.isScrollInProgress }.first { it }
        }
        if (interrupted != null) continue
        pagerState.awaitIdle()
        pagerState.scrollToPage(pagerState.settledPage + 1)
    }
}

/** 挂起直到没有任何手势在改变 pager */
private suspend fun PagerState.awaitIdle() {
    snapshotFlow { isScrollInProgress }.first { !it }
}

@Composable
private fun CarouselItem(
    carousel: Carousel,
    showTitle: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.clickable(role = Role.Button, onClick = onClick),
    ) {
        Image(
            model = carousel.imageUrl,
            // 标题显示时由下面的文字朗读；隐藏后改由图片承担这份读屏描述
            contentDescription = if (showTitle) null else carousel.title,
            contentScale = ContentScale.Crop,
            // 底边按 alpha 擦掉，露出页面底色，而不是盖一层发雾的渐变
            modifier = Modifier
                .fillMaxSize()
                .fadeOutBottom(BottomFadeHeight),
        )
        if (showTitle) {
            Text(
                text = carousel.title,
                style = MaterialTheme.typography.titleMedium,
                // 颜色跟页面底色走而不是写死白：底部已经渐隐成背景色，白字在日间会消失
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(Theme.spacing.lg),
            )
        }
    }
}

/**
 * 底边淡出：把已绘制内容的底部**擦成透明**（`BlendMode.DstIn`），露出页面底色。
 *
 * 不是盖一层「透明 → 背景色」的渐变：盖渐变数学上是「图 + 越来越多的白」，中间段读起来是一层白雾，
 * 图的颜色被冲淡且永远盖不干净。这里用白色 alpha 1 → 0 的渐变去**乘**已有像素的 alpha，
 * alpha 为 0 的地方像素真的消失，底色原样透出来。
 *
 * 三个必要条件：`CompositingStrategy.Offscreen`（`DstIn` 只作用于本层合成结果，否则会擦掉整页）、
 * 渐变覆盖 0..1、终点必须是 1f（否则底边留一条没擦净的 alpha）。
 * 曲线用缓入采样而不是直线：直线在起点处斜率突变，人眼会在那里读出一条 Mach band。
 *
 * 按固定高度 [fadeHeight] 算起点而不是百分比：收边宽窄是固定视觉量，与图多高无关。
 */
private fun Modifier.fadeOutBottom(fadeHeight: Dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val start = if (size.height > 0f) {
            ((size.height - fadeHeight.toPx()) / size.height).coerceIn(0f, 1f)
        } else {
            1f
        }
        val span = 1f - start
        fun at(t: Float): Float = start + span * t

        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.White,
                at(0.10f) to Color.White.copy(alpha = 0.72f),
                at(0.25f) to Color.White.copy(alpha = 0.48f),
                at(0.42f) to Color.White.copy(alpha = 0.28f),
                at(0.62f) to Color.White.copy(alpha = 0.13f),
                at(0.82f) to Color.White.copy(alpha = 0.04f),
                1f to Color.White.copy(alpha = 0f),
            ),
            blendMode = BlendMode.DstIn,
        )
    }
