package com.liomix.mikomi.core.componentpro

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import com.liomix.mikomi.core.theme.Theme

/** 全局共享转场作用域：由 app 的 [SharedFlightLayout] 提供 */
private val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** 当前页的共享飞行作用域：由该页的 [SharedFlightHost] 提供 */
@Stable
class SharedFlightScope internal constructor(
    private val shared: SharedTransitionScope,
    private val visibility: AnimatedVisibilityScope,
    private val defaultBoundsTransform: BoundsTransform,
) {
    /** 整块内容一起飞（如封面图）：内容跟着边界缩放 */
    @Composable
    internal fun element(
        modifier: Modifier,
        key: Any,
        shape: Shape,
        boundsTransform: BoundsTransform?,
    ): Modifier = with(shared) {
        modifier.sharedElement(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = visibility,
            boundsTransform = boundsTransform ?: defaultBoundsTransform,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }

    /** 容器边界飞、两端内容各自淡入淡出（如搜索框：壳是同一条胶囊，内容会换） */
    @Composable
    internal fun bounds(
        modifier: Modifier,
        key: Any,
        shape: Shape,
        boundsTransform: BoundsTransform?,
        enter: EnterTransition?,
        exit: ExitTransition?,
    ): Modifier = with(shared) {
        val motion = Theme.motion
        modifier.sharedBounds(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = visibility,
            enter = enter ?: fadeIn(tween(motion.quickMs, easing = motion.enterEasing)),
            exit = exit ?: fadeOut(tween(motion.quickMs, easing = motion.enterEasing)),
            boundsTransform = boundsTransform ?: defaultBoundsTransform,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}

private val LocalSharedFlightScope = staticCompositionLocalOf<SharedFlightScope?> { null }

/**
 * 共享飞行宿主：放在 `NavHost` 外层，让不同页面的同 key 元素进入同一个共享坐标系。
 * 它只是 `SharedTransitionLayout` 的统一入口，页面自己不认识这个作用域。
 */
@Composable
fun SharedFlightLayout(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    SharedTransitionLayout(modifier = modifier) {
        CompositionLocalProvider(LocalSharedTransitionScope provides this, content = content)
    }
}

/**
 * 单个页面的共享飞行作用域：在导航目标的 `composable` 里包住页面，
 * 把该页的 `animatedVisibilityScope` 交给共享转场，它才知道这一页何时进场 / 退场。
 *
 * 边界节奏按页面角色统一（不再看两边宽度猜）：
 * - [coverEntry] = true 只给封面落点页（详情）：放大进入按 `coverEnterMs`，与详情区块入场同窗；
 * - 其余页面（来源页、返回、同层卡片联动）一律 `standardMs`，同一对页面不会因列宽差异忽快忽慢。
 * Search 这类需要更短节奏的可在调用处显式传 `boundsTransform`（搜索胶囊本身已有自己的标准节奏）。
 */
@Composable
fun SharedFlightHost(
    animatedVisibilityScope: AnimatedVisibilityScope,
    coverEntry: Boolean = false,
    content: @Composable () -> Unit,
) {
    val shared = LocalSharedTransitionScope.current
    if (shared == null) {
        content()
        return
    }
    val motion = Theme.motion
    val scope = remember(shared, animatedVisibilityScope, motion, coverEntry) {
        SharedFlightScope(
            shared = shared,
            visibility = animatedVisibilityScope,
            defaultBoundsTransform = BoundsTransform { initialBounds, targetBounds ->
                val expandingIntoCover = coverEntry && targetBounds.width > initialBounds.width
                tween(
                    durationMillis = if (expandingIntoCover) motion.coverEnterMs else motion.standardMs,
                    easing = motion.enterEasing,
                )
            },
        )
    }
    CompositionLocalProvider(LocalSharedFlightScope provides scope, content = content)
}

/**
 * 整块共享元素飞行（封面）：不在 [SharedFlightHost] 里时退化为普通内容，不改变外观。
 *
 * @param key 两端共用的稳定标识
 * @param shape 飞行中裁切形状（与落点一致，圆角不会在飞行中跳）
 * @param boundsTransform 显式覆写边界动画；不传走宿主默认（展开 `coverEnterMs` / 收回 `standardMs`）
 */
@Composable
fun Modifier.sharedFlightElement(
    key: Any,
    shape: Shape,
    boundsTransform: BoundsTransform? = null,
): Modifier {
    val scope = LocalSharedFlightScope.current ?: return this
    return scope.element(this, key, shape, boundsTransform)
}

/**
 * 容器共享边界飞行（壳一起变，内容淡入淡出）：用于「首页搜索入口 → 搜索页顶栏搜索框」这类
 * 外形同构、两端内容不同的组件。
 *
 * @param key 两端共用的稳定标识
 * @param shape 胶囊 / 容器的裁切形状
 * @param boundsTransform 显式覆写边界动画；不传走宿主默认
 * @param enter 目标页内容淡入；不传用 `quickMs` 淡入
 * @param exit 来源页内容淡出；不传用 `quickMs` 淡出
 */
@Composable
fun Modifier.sharedFlightBounds(
    key: Any,
    shape: Shape,
    boundsTransform: BoundsTransform? = null,
    enter: EnterTransition? = null,
    exit: ExitTransition? = null,
): Modifier {
    val scope = LocalSharedFlightScope.current ?: return this
    return scope.bounds(this, key, shape, boundsTransform, enter, exit)
}

/**
 * 首页搜索入口与搜索页顶栏搜索框共用的共享飞行：
 * - 唯一 key：两端不各自写字符串，改一处就同步；
 * - 都是 40dp 高的圆形胶囊，壳随边界从首页位置展开到顶栏；
 * - 两端内容（提示文字 / 输入框）按共享边界的默认进入 / 退出淡入淡出；
 * - 飞行时长用标准页面节奏（`standardMs`）而不是封面的 `coverEnterMs`：
 *   页面其余部分同时淡入，搜索框不该独自飞完还停在屏幕上等半拍。
 */
private const val SearchPillKey = "shared-search-pill"

@Composable
fun Modifier.searchPillFlight(): Modifier {
    val motion = Theme.motion
    val boundsTransform = remember(motion) {
        BoundsTransform { _, _ ->
            tween(durationMillis = motion.standardMs, easing = motion.enterEasing)
        }
    }
    return sharedFlightBounds(
        key = SearchPillKey,
        shape = CircleShape,
        boundsTransform = boundsTransform,
    )
}
