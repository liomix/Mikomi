package com.liomix.mikomi.core.componentpro

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import com.liomix.mikomi.core.component.Image
import com.liomix.mikomi.core.component.ImageLoadState
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.theme.Theme

/** 全局共享转场作用域：由 app 的 [EnterCoverLayout] 提供 */
private val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** 当前页的入场封面作用域：由该页的 [EnterCoverHost] 提供 */
@Stable
class EnterCoverScope internal constructor(
    private val shared: SharedTransitionScope,
    private val visibility: AnimatedVisibilityScope,
    private val boundsTransform: BoundsTransform,
) {
    @Composable
    internal fun Modifier.fly(key: Any, shape: Shape): Modifier = with(shared) {
        sharedElement(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = visibility,
            boundsTransform = boundsTransform,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}

private val LocalEnterCoverScope = staticCompositionLocalOf<EnterCoverScope?> { null }

/**
 * 入场封面共享转场宿主：放在 `NavHost` 外层，让首页与详情页的封面进入同一个共享坐标系。
 */
@Composable
fun EnterCoverLayout(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    SharedTransitionLayout(modifier = modifier) {
        CompositionLocalProvider(LocalSharedTransitionScope provides this, content = content)
    }
}

/**
 * 单个页面的入场封面作用域：在导航目标的 `composable` 里包住页面，
 * 用该页的 [animatedVisibilityScope] 告诉共享转场这一页何时进场 / 退场。
 */
@Composable
fun EnterCoverHost(
    animatedVisibilityScope: AnimatedVisibilityScope,
    content: @Composable () -> Unit,
) {
    val shared = LocalSharedTransitionScope.current
    if (shared == null) {
        content()
        return
    }
    val motion = Theme.motion
    val scope = remember(shared, animatedVisibilityScope, motion) {
        EnterCoverScope(
            shared = shared,
            visibility = animatedVisibilityScope,
            // 封面放大飞入详情：时长覆盖到详情 L2 入场结束，落地即入场完；
            // 缩回首页没有后续入场，沿用标准页面转场时长，不拖慢返回
            boundsTransform = BoundsTransform { initialBounds, targetBounds ->
                val expanding = targetBounds.width > initialBounds.width
                tween(
                    durationMillis = if (expanding) motion.coverEnterMs else motion.standardMs,
                    easing = motion.enterEasing,
                )
            },
        )
    }
    CompositionLocalProvider(LocalEnterCoverScope provides scope, content = content)
}

/**
 * 入场封面：首页卡片与详情页封面共用的那一张竖版封面。
 *
 * 同一个番剧在两处用同一个 key 登记为共享元素：从首页进详情时，封面按目标尺寸等比放大飞入详情封面区，
 * 飞入时长与详情页区块入场对齐（`Motion.coverEnterMs`），落地时入场正好播完；返回时等比缩小飞回首页，
 * 沿用标准页面转场时长。两端共用 [AnimeCardDefaults.CoverAspectRatio]，
 * 任意进度下宽高比恒为 2:3，所以缩放始终等比、不会变形。
 *
 * 不在 [EnterCoverHost] 里时（预览、其他页面）退化成普通封面，行为不变。
 */
@Composable
fun EnterCover(
    anime: Anime,
    modifier: Modifier = Modifier,
    onLoadStateChange: ((ImageLoadState) -> Unit)? = null,
) {
    EnterCoverFrame(anime = anime, modifier = modifier) {
        Image(
            model = anime.coverImageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            onLoadStateChange = onLoadStateChange,
        )
    }
}

/** 已持有同一份 [Painter]（如详情页封面与模糊背景共用一次加载）时的入口 */
@Composable
fun EnterCover(
    anime: Anime,
    modifier: Modifier = Modifier,
    painter: Painter,
) {
    EnterCoverFrame(anime = anime, modifier = modifier) {
        Image(
            painter = painter,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun EnterCoverFrame(
    anime: Anime,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val scope = LocalEnterCoverScope.current
    // 飞行期间落点不画任何占位/底色，直接透出页面背景；共享封面落地时由目标内容无缝接管
    Box(
        modifier = modifier
            .aspectRatio(AnimeCardDefaults.CoverAspectRatio)
            .clip(shape),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(enterCoverTransition(scope, anime.id, shape)),
        ) {
            content()
        }
    }
}

@Composable
private fun enterCoverTransition(scope: EnterCoverScope?, animeId: String, shape: Shape): Modifier =
    if (scope == null) {
        Modifier
    } else {
        with(scope) { Modifier.fly(key = "enter-cover:$animeId", shape = shape) }
    }

/**
 * 入场封面与详情头部背景共用的一张图：优先 coverUrl（首页卡片已加载并落盘），
 * 缺失才退回横幅图。同一份来源，详情头部不用再等另一张未缓存的图。
 */
val Anime.coverImageUrl: String?
    get() = coverUrl ?: bannerUrl
