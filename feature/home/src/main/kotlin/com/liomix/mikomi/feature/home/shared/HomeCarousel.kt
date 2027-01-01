package com.liomix.mikomi.feature.home.shared

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Image
import com.liomix.mikomi.core.component.ImageLoadState
import com.liomix.mikomi.core.component.R as ComponentR
import com.liomix.mikomi.core.componentpro.shatter.Shatter
import com.liomix.mikomi.core.componentpro.shatter.ShatterHost
import com.liomix.mikomi.core.componentpro.shatter.ShatterStyle
import com.liomix.mikomi.core.componentpro.motion.sharedCoverElement
import com.liomix.mikomi.core.componentpro.motion.sharedWideTitleElement
import com.liomix.mikomi.core.componentpro.shatter.rememberShatterState
import com.liomix.mikomi.core.componentpro.motion.toImageAlignment
import com.liomix.mikomi.core.model.Carousel
import com.liomix.mikomi.core.model.CoverShape
import com.liomix.mikomi.core.model.bannerCrop
import com.liomix.mikomi.core.model.sharedElementKey
import com.liomix.mikomi.core.theme.Theme
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 轮播的尺寸规则。
 *
 * 轮播图来自 **Mikomi-Res 远程资源**（`carousel/carousel.json` 的 `imageUrl`，GitHub Pages / 镜像托管，
 * 改仓库 push 即生效，不在安装包里）；这里的比例同时也是远程素材的出图规格。
 */
object HomeCarouselDefaults {
    /**
     * 轮播宽高比 24:19：基准取 360dp 宽手机上的头图区（宽 360dp × 高 240 + 状态栏 41 + 4 = 285dp）。
     * 宽度铺满屏幕、高度随宽度等比：平板单列时等比变高，封面素材不会被拉长或裁切。
     *
     * **远程素材规格**：`carousel.json` 里的 `imageUrl` 按 24:19 出图，母图建议 **3072×2432 px**
     * （单列平板 768dp 宽 × 4 倍密度；手机 4x 仅需 1440×1140），由 Coil 按视图尺寸降采样显示；
     * 全设备共用这一张母图，不按设备分辨率准备多套。
     */
    const val AspectRatio = 24f / 19f

    /** 按轮播宽度推出高度（页面算滚动进度等 Dp 值用，与组件内部同一比例） */
    fun heightFor(width: Dp): Dp = width / AspectRatio
}

/** 底边收边高度：12dp 配缓入曲线，约等于 32dp 直线的观感，再长会冲淡画面 */
private val BottomFadeHeight = 12.dp

/** 自动翻页间隔：15s 才翻一次，用户多数时间在看下面的网格，翻太勤会把视线一直往回拽 */
private const val AUTO_SCROLL_INTERVAL_MS = 15_000L

/** 图内视差比例：图比页签慢 6%，同时按偏移放大同量避免露边 */
private const val ImageParallax = 0.06f

/** 标题错峰：离中心时下沉 6dp，随页靠近上浮落位；透明度用 fraction² 晚入早退 */
private val TitleSettleShift = 6.dp

/** 自动翻页时长：比手滑落地慢得多，像镜头缓缓推过去，而不是甩过去 */
private const val AutoScrollMillis = 620
/**
 * 首页轮播：整张封面铺满，标题直接压在图上，底边渐隐成页面底色。
 *
 * 视觉上只有三件事：图、标题、底边擦除 —— 不压暗画面、不加评分胶囊、不摆指示器
 * （头图就几张，翻页本身看得见）。整页贴边铺满、页间零间距、邻页不缩不淡：
 * 静止时屏上只有一张满宽图，不会在两侧切出底色白边；滑动时两页直接贴边交接。
 *
 * 默认图与远程轮播**互斥**，默认图只是一次性占位，不是常驻背景：
 * 1. 数据未到 / 远程图还在路上：默认图（`carousel_default`）盖在最上层，不透明地撑住头图位；
 *    下层 pager 已经把当前页图载好，但被默认图挡着，不露脸、不接受滑动、也不自动翻页；
 * 2. 当前页远程图成功载入 → 触发 [Shatter]：抓帧那两帧里下层远程图已画好，
 *    随后默认图整张粉成尘埃飘散（粒子层同时吃掉触摸）；
 * 3. 粉碎播完回调里把默认图层摘掉，从此只剩远程轮播 —— 不叠两层、不常驻、不重播。
 * 请求失败 / 没数据就一直停在占位帧，默认图兜底，不会露出空白。
 *
 * 底边擦除按可见层各自挂：远程每页的封面图（在共享元素转场的节点层里，转场中也带着同一道擦除）、
 * 默认图与粒子层；标题离底边一档以上，不受 12dp 擦除带影响。
 *
 * 整页跟手滑动，不靠邻页缩放/透明或页间距做假层次（那两道叠出来就是一条纯底色白边）：
 * 同一份拖拽进度只驱动区内的图内视差与标题错峰 —— 画面比页签慢 6%、向中心收拢并等比放大补边，
 * 标题用平方曲线晚入早退并下沉 6dp 后上浮落位。松手统一用无回弹的减速曲线落地
 * （`tween(standardMs, enterEasing)`），不再硬切；自动翻页只在揭示完成后、[autoPlay] 为真且多于一张时跑，
 * 慢一档（[AutoScrollMillis]），静止满 [AUTO_SCROLL_INTERVAL_MS] 才翻，规则见 [autoScroll]。
 * 页码与内容绑定：换了一组图就重新从第一张开始。
 * 默认图是否已揭示记在 `rememberSaveable`：懒网格把这一格回收后再滑回来，不会再把默认图盖回来。
 *
 * 尺寸按 [aspectRatio]（默认 [HomeCarouselDefaults.AspectRatio]，24:19）由宽度推出高度：
 * 宽度铺满父容器（出血到屏幕两侧由调用方用布局偏移处理），高度等比；
 * 平板单列时等比放大，封面素材与区域比例始终一致、不裁切。
 *
 * @param items 轮播项，图取 [Carousel.bannerUrl]，标题取 [Carousel.title]
 * @param onAnimeClick 点了某张图，回调这张轮播项（[Carousel]）
 * @param autoPlay 当前是否允许自动翻页：滚出屏幕后由页面置 false，省掉不可见的切图与解码
 * @param showTitle 是否在图上显示标题（对应设置里的「隐藏标题」取反）；隐藏时仍由图片承担读屏描述
 */
@Composable
fun HomeCarousel(
    items: List<Carousel>,
    onAnimeClick: (Carousel) -> Unit,
    modifier: Modifier = Modifier,
    aspectRatio: Float = HomeCarouselDefaults.AspectRatio,
    autoPlay: Boolean = true,
    showTitle: Boolean = true,
) {
    val ids = items.map { it.id }
    // 默认图是否已经粉碎退场：一旦为真，默认层不再参与组合（与远程轮播互斥）
    var revealed by rememberSaveable { mutableStateOf(false) }
    val shatterState = rememberShatterState()
    // 已成功载入的远程图地址：只用来按「当前页」判定揭晓时机
    val loadedBannerUrls = remember(ids) { mutableStateOf(emptySet<String>()) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio),
    ) {
        // 视差用像素位移：页宽就是轮的满宽
        val pageWidthPx = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
        // 底边渐隐挂到每张图自己身上（见下）：共享元素转场录制的是 Image 这一层，
        // 若还留在整叠外面，转场期间不参与擦除、落地才突然出现，底边会闪一下
        Box(
            modifier = Modifier
                .fillMaxSize(),
        ) {
            if (items.isNotEmpty()) {
                // 页码与内容绑定：id 序列变了就重建 pager，而不是沿用旧页码
                key(ids) {
                    val pageCount = Int.MAX_VALUE
                    // 无限 pager 从「中段」起步，但中段本身不是逻辑第 0 页：
                    // 对齐到 size 的整数倍，取模后首帧恒为第一张
                    val startPage = pageCount / 2 / items.size * items.size
                    val pagerState = rememberPagerState(
                        initialPage = startPage,
                        pageCount = { pageCount },
                    )

                    // 当前页远程图已成功载入 → 立刻粉碎盖在上面的默认图
                    val bannerUrl = items[pagerState.currentPage.mod(items.size)].bannerUrl
                    val currentReady = bannerUrl in loadedBannerUrls.value
                    LaunchedEffect(revealed, currentReady) {
                        if (!revealed && currentReady) {
                            shatterState.shatter()
                        }
                    }

                    val latestAutoPlay by rememberUpdatedState(autoPlay)
                    val motion = Theme.motion
                    // 揭示完成 && 页在屏内：自动翻页才允许；条件变化不重启协程，只切开关
                    LaunchedEffect(items.size) {
                        if (items.size <= 1) return@LaunchedEffect
                        autoScroll(
                            pagerState = pagerState,
                            enabled = { revealed && latestAutoPlay },
                            pageSpec = tween(
                                durationMillis = AutoScrollMillis,
                                easing = motion.enterEasing,
                            ),
                        )
                    }

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        // 默认图还盖着时 pager 在下面只负责载图，不接受滑动
                        userScrollEnabled = revealed,
                        // 相邻页预组合一页：滑动时已经是画好的图，而不是刚起请求的空白
                        beyondViewportPageCount = 1,
                        flingBehavior = PagerDefaults.flingBehavior(
                            state = pagerState,
                            // 松手减速落到整页：不用默认弹簧，避免回弹/过冲，也不硬切
                            snapAnimationSpec = tween(
                                durationMillis = motion.standardMs,
                                easing = motion.enterEasing,
                            ),
                        ),
                    ) { page ->
                        val carousel = items[page.mod(items.size)]
                        // 相对页偏移：0 = 居中，正数 = 向左滑出，负数 = 从右滑入；只在绘制阶段读
                        val pageOffset: () -> Float = {
                            ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                                .coerceIn(-1f, 1f)
                        }
                        CarouselItem(
                            carousel = carousel,
                            showTitle = showTitle,
                            pageOffset = pageOffset,
                            pageWidthPx = pageWidthPx,
                            // 只有当前显示的页登记共享元素转场：无限 pager 会预组合左右相邻页，
                            // 2 张图时两侧邻页按 mod 都落在同一张上，同 key 出现两份会把彼此当成共享配对，
                            // 在别的页面转场时把轮播图画到插值位置闪一下
                            sharedElementKey = if (page == pagerState.currentPage) carousel.sharedElementKey else null,
                            onLoaded = {
                                val bannerUrl = carousel.bannerUrl
                                if (bannerUrl !in loadedBannerUrls.value) loadedBannerUrls.value = loadedBannerUrls.value + bannerUrl
                            },
                            onClick = { onAnimeClick(carousel) },
                            // 整页自身不缩放不淡出：两页贴边交接，不留底色缝
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            if (!revealed) {
                // 默认图盖在最上层：不透明，占位期完全遮住下层远程轮播；
                // 远程图就绪后由 Shatter 拍成贴图粉碎掉，播完整层摘除。
                // 本地宿主圈在底边渐隐层里面：尘粒与默认图继承同一条擦除（不交给外层页面宿主）
                ShatterHost(
                    modifier = Modifier
                        .matchParentSize()
                        .fadeOutBottom(BottomFadeHeight),
                ) {
                    Shatter(
                        state = shatterState,
                        onShattered = { revealed = true },
                        // 整页默认图面积最大：用样式1粗粒，避免细粒撞粒子上限白白多算一倍粒子
                        style = ShatterStyle.Coarse,
                        modifier = Modifier.matchParentSize(),
                    ) {
                        Image(
                            model = ComponentR.drawable.carousel_default,
                            // 纯占位图：不占读屏；有数据时由标题与远程图描述
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 自动翻页三条规则：
 * 1. 静止满 [AUTO_SCROLL_INTERVAL_MS] 才翻，翻完重新计时；
 * 2. 计时中用户一碰（`isScrollInProgress` 变真）或页面离开视口（[enabled] 变假）本轮作废，
 *    满足条件后重新计时；
 * 3. 到点时用户还按着，等他松手再翻，而不是放弃这一轮。
 *
 * 翻页本身用 [pageSpec] 缓缓滑到下一页，不再是瞬移；被用户手势抢占时让位给手滑，
 * 只有协程本身被取消（离开组合）才向外抛。
 */
private suspend fun autoScroll(
    pagerState: PagerState,
    enabled: () -> Boolean,
    pageSpec: AnimationSpec<Float>,
) {
    while (true) {
        pagerState.awaitIdle()
        if (!enabled()) {
            snapshotFlow { enabled() }.first { it }
            continue
        }
        val interrupted = withTimeoutOrNull(AUTO_SCROLL_INTERVAL_MS) {
            snapshotFlow { pagerState.isScrollInProgress || !enabled() }.first { it }
        }
        if (interrupted != null) continue
        pagerState.awaitIdle()
        try {
            pagerState.animateScrollToPage(pagerState.settledPage + 1, animationSpec = pageSpec)
        } catch (e: CancellationException) {
            // 先确认是不是本协程被取消（离开组合）；不是则只是被用户手势抢占，让位后重新计时
            currentCoroutineContext().ensureActive()
        }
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
    pageOffset: () -> Float,
    pageWidthPx: Int,
    sharedElementKey: String?,
    onLoaded: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sharedCoverModifier = if (sharedElementKey != null) {
        Modifier.sharedCoverElement(
            sharedElementKey = sharedElementKey,
            coverShape = CoverShape.Wide,
            // 轮播整页出血、静止时是直角：共享元素转场起点保持直角（不让圆角在起跳瞬间突然冒出来），
            // 只有最后一段淡入的详情封面带 12dp 圆角，两端圆角靠换场自然衔接；返回时相反
            shape = RectangleShape,
        )
    } else {
        Modifier
    }
    Box(
        modifier = modifier.clickable(role = Role.Button, onClick = onClick),
    ) {
        // 视差层会放大 + 平移：先裁到本页范围，别让画面溢进页间距
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds(),
        ) {
            Image(
                model = carousel.bannerUrl,
                // 标题显示时由下面的文字朗读；隐藏后改由图片承担这份读屏描述
                contentDescription = if (showTitle) null else carousel.title,
                contentScale = ContentScale.Crop,
                // 转场中节点被压窄成详情封面比例时，与详情端用同一取景中心，两端裁出同一块画面
                alignment = carousel.bannerCrop.toImageAlignment(),
                onLoadStateChange = { state ->
                    if (state == ImageLoadState.Success) onLoaded()
                },
                // 底边渐隐放进共享层里（在 sharedCoverElement 之后），转场中与落地后都有同一道擦除；
                // 共享元素转场把匹配到的节点提到覆盖层，父级的擦除不会跟着走，所以不能留在外面。
                // 进度只在绘制阶段读
                modifier = Modifier
                    .fillMaxSize()
                    .then(sharedCoverModifier)
                    .fadeOutBottom(BottomFadeHeight)
                    .graphicsLayer {
                        val offset = pageOffset()
                        val pull = abs(offset)
                        // 画面比页慢 6%：向中心收拢，同时等比放大同量（两边各多 6%×偏移）
                        // 盖住平移露出的边；偏移归零回到原比例、原位
                        val zoom = 1f + 2f * ImageParallax * pull
                        scaleX = zoom
                        scaleY = zoom
                        translationX = offset * ImageParallax * pageWidthPx
                    },
            )
        }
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
                    .graphicsLayer {
                        // 标题错峰：出页先退、入页晚到（平方曲线），并从上浮 6dp 落位
                        val fraction = (1f - abs(pageOffset())).coerceIn(0f, 1f)
                        alpha = fraction * fraction
                        translationY = (1f - fraction) * TitleSettleShift.toPx()
                    }
                    .padding(Theme.spacing.lg)
                    // 标题与封面分开登记：标题共享自己的边界（宽幅入口节奏与封面同步），
                    // 隐藏标题时不登记，详情页照常显示自己的标题
                    .sharedWideTitleElement(sharedElementKey = sharedElementKey),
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
