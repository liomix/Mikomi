package com.liomix.mikomi.core.componentpro.motion

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import com.liomix.mikomi.core.theme.Theme

/** 全局共享元素转场作用域：由 app 的 [SharedElementLayout] 提供 */
private val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/**
 * 当前页的共享元素转场作用域：由该页的 [SharedElementHost] 提供。
 *
 * 只负责「怎么登记」：把共享元素 / 共享边界挂到全局转场坐标系，并按页面声明决定渲染层级；
 * 具体某个族走整块还是边界、用哪条节奏，全部由调用方（各族入口）显式传入，这里不猜页面身份。
 */
@Stable
class SharedElementScope internal constructor(
    private val transitionScope: SharedTransitionScope,
    private val visibility: AnimatedVisibilityScope,
    private val defaultBoundsTransform: BoundsTransform,
    private val renderInPlace: Boolean,
) {
    /** 整块共享：同一条目内容跟着边界一起缩放（Cover 族） */
    @Composable
    internal fun sharedElement(
        modifier: Modifier,
        key: Any,
        shape: Shape,
        boundsTransform: BoundsTransform?,
    ): Modifier = with(transitionScope) {
        modifier.sharedElement(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = visibility,
            boundsTransform = boundsTransform ?: defaultBoundsTransform,
            // 页面声明留在自身层级里时不做全局浮层：由所在容器（网格 / 卡片）裁剪，不会盖到页面头部上
            renderInOverlayDuringTransition = !renderInPlace,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }

    /** 共享边界：容器边界负责变形、两端内容各自换场（Banner / Title / SearchBox 族） */
    @Composable
    internal fun sharedBounds(
        modifier: Modifier,
        key: Any,
        shape: Shape,
        boundsTransform: BoundsTransform?,
        enter: EnterTransition?,
        exit: ExitTransition?,
    ): Modifier = with(transitionScope) {
        val motion = Theme.motion
        modifier.sharedBounds(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = visibility,
            enter = enter ?: fadeIn(tween(motion.quickMs, easing = motion.enterEasing)),
            exit = exit ?: fadeOut(tween(motion.quickMs, easing = motion.enterEasing)),
            boundsTransform = boundsTransform ?: defaultBoundsTransform,
            renderInOverlayDuringTransition = !renderInPlace,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}

private val LocalSharedElementScope = staticCompositionLocalOf<SharedElementScope?> { null }

/**
 * 共享元素转场的全局宿主：放在 `NavHost` 外层，让不同页面的同 key 元素进入同一个共享坐标系。
 * 它只是 `SharedTransitionLayout` 的统一入口，页面自己不认识这个作用域。
 */
@Composable
fun SharedElementLayout(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    SharedTransitionLayout(modifier = modifier) {
        CompositionLocalProvider(LocalSharedTransitionScope provides this, content = content)
    }
}

/**
 * 单个页面的共享元素转场宿主：在导航目标的 `composable` 里包住页面，
 * 把该页的 `animatedVisibilityScope` 交给共享元素转场，它才知道这一页何时进场 / 退场。
 *
 * 时长与曲线不在这里决定：节奏归族（见 `SharedFamily.kt`），各族入口显式自带；
 * 宿主只提供公共默认值兜底，不再按页面身份（如详情落点页）改默认时长。
 *
 * 渲染层级按页面容器声明：
 * - [renderInPlace] = true：共享元素留在页面自身层级里做形变，由所在容器（如带头部条的收藏网格）裁剪，
 *   不会浮到页面上方盖住头部 —— 给带页内头部 / 列表容器的页面用；
 * - 默认 false：浮到全局共享转场浮层（跨页封面去详情这类需要越过页面层级的情况）。
 */
@Composable
fun SharedElementHost(
    animatedVisibilityScope: AnimatedVisibilityScope,
    renderInPlace: Boolean = false,
    content: @Composable () -> Unit,
) {
    val shared = LocalSharedTransitionScope.current
    if (shared == null) {
        content()
        return
    }
    val defaultBounds = rememberSharedElementBoundsTransform()
    val scope = remember(shared, animatedVisibilityScope, defaultBounds, renderInPlace) {
        SharedElementScope(
            transitionScope = shared,
            visibility = animatedVisibilityScope,
            defaultBoundsTransform = defaultBounds,
            renderInPlace = renderInPlace,
        )
    }
    CompositionLocalProvider(LocalSharedElementScope provides scope, content = content)
}

/**
 * 整块共享元素（Cover 族）：不在 [SharedElementHost] 里时退化为普通内容，不改变外观。
 *
 * @param key 两端共用的稳定标识
 * @param shape 共享元素转场中的裁切形状（与落点一致，圆角不会在转场中跳）
 * @param boundsTransform 边界动画；族入口传入族规则，不传走宿主默认
 */
@Composable
internal fun Modifier.sharedElementNode(
    key: Any,
    shape: Shape,
    boundsTransform: BoundsTransform? = null,
): Modifier {
    val scope = LocalSharedElementScope.current ?: return this
    return scope.sharedElement(this, key, shape, boundsTransform)
}

/**
 * 共享边界（Banner / Title / SearchBox 族）：容器边界负责变形、两端内容各自换场。
 *
 * @param key 两端共用的稳定标识
 * @param shape 胶囊 / 容器的裁切形状
 * @param boundsTransform 边界动画；族入口传入族规则，不传走宿主默认
 * @param enter 目标内容淡入
 * @param exit 来源内容淡出
 */
@Composable
internal fun Modifier.sharedBoundsNode(
    key: Any,
    shape: Shape,
    boundsTransform: BoundsTransform? = null,
    enter: EnterTransition? = null,
    exit: ExitTransition? = null,
): Modifier {
    val scope = LocalSharedElementScope.current ?: return this
    return scope.sharedBounds(this, key, shape, boundsTransform, enter, exit)
}
