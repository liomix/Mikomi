package com.liomix.mikomi.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Immutable
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import com.liomix.mikomi.core.model.PageMotion
import com.liomix.mikomi.core.theme.Motion
import com.liomix.mikomi.feature.detail.DetailRoute
import com.liomix.mikomi.feature.home.HomeRoute
import com.liomix.mikomi.feature.player.PlayerRoute
import com.liomix.mikomi.feature.profile.ProfileCollectRoute
import com.liomix.mikomi.feature.profile.ProfileRoute
import com.liomix.mikomi.feature.search.SearchRoute
import com.liomix.mikomi.feature.search.SearchResultRoute

/**
 * L1 页面转场的具名语义：按「从哪类页面到哪类页面」分流，不按某个具体页面写死。
 *
 * - [Push]：一级页 → 二级页、二级页之间（有层级关系）—— 不透明整页右滑入 / 左让 1/3 视差；
 * - [Sibling]：一级页之间（平级）—— 只交叉淡化，不带方向位移；
 * - [SharedElement]：共享元素配对页 —— 页面本体只淡化让位，旧页更快退场，把主运动让给共享元素转场；
 * - [Stage]：详情页 ⇄ 播放页 —— 播放页像舞台从下方升起盖在详情之上，详情原地淡出微缩；
 * - [Fade]：设置里选了「淡入淡出」时，所有切换统一走纯淡入淡出。
 */
private enum class PageTransitionKind { Push, Sibling, SharedElement, Stage, Fade }

/** 页面转场里会用到的固定位移/缩放比例：只在这一处取名，不让分数散落在 lambda 里 */
private object PageTransitionDefaults {
    /** Push 旧页退让的视差比例：新页走满一屏，旧页向左让出 1/3 屏 */
    const val PushParallaxDivisor = 3

    /** Stage 播放页从底部升起的相对高度 */
    const val StageRiseDivisor = 10

    /** 详情退后时保留的轻微缩放：只退一点，不露出底边又不失纵深 */
    const val StageExitScale = 0.98f
}

/**
 * L1 页面转场系统：全 App 唯一配置处（挂在 `NavHost` 上），页面自己不写转场。
 *
 * **入场和退场成对实现**：每次切换由新页 `enter` + 旧页 `exit` 组成；返回由
 * `popEnter` + `popExit` 反向重演同一组语义，不做只进场不退场。
 *
 * 时长与曲线按运动类型分流，不共用一套：
 * - **方向性整页位移**（[PageTransitionKind.Push] / [PageTransitionKind.Stage]）：两页共用
 *   [Motion.pageMs] + [Motion.enterEasing]，整页不透明地一进一退 —— 不用 alpha 淡化，
 *   避免两页同时半透明叠影和整页离屏层；
 * - **非方向性淡化**（[PageTransitionKind.Sibling] / [PageTransitionKind.Fade] /
 *   [PageTransitionKind.SharedElement]）：新页用 [Motion.standardMs] + [Motion.enterEasing] 减速落位，
 *   旧页用 [Motion.exitMs] + [Motion.exitEasing] 加速清出，不让两页长时间各半透明叠在一起。
 *
 * 视觉口径：
 * - 层级进入：新页从右侧铺满滑入，旧页向左退让 1/3 屏做视差；返回完全逆过程；
 * - 平级切换：新页淡入、旧页快速淡出，无方向暗示，底栏保持不动；
 * - 共享元素配对页：页面本体只淡化让位，旧页更快退场，共享元素自己变形，不与页面运动抢方向；
 * - 详情 ⇄ 播放：播放页从下方升起（约屏高 1/10），详情原地淡出微缩 0.98；返回反向。
 */
@Immutable
class PageTransitions(motion: Motion, private val pageMotion: PageMotion) {
    private val pageMs: Int = motion.pageMs
    private val fadeInMs: Int = motion.standardMs
    private val fadeOutMs: Int = motion.exitMs
    private val enterCurve: Easing = motion.enterEasing
    private val exitCurve: Easing = motion.exitEasing

    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when (kindOf()) {
            PageTransitionKind.Sibling, PageTransitionKind.Fade ->
                fadeIn(tween(fadeInMs, easing = enterCurve))
            PageTransitionKind.SharedElement ->
                fadeIn(tween(fadeInMs, easing = enterCurve))
            PageTransitionKind.Stage ->
                slideInVertically(tween(pageMs, easing = enterCurve)) { height ->
                    height / PageTransitionDefaults.StageRiseDivisor
                }
            PageTransitionKind.Push ->
                slideInHorizontally(tween(pageMs, easing = enterCurve)) { width -> width }
        }
    }

    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when (kindOf()) {
            PageTransitionKind.Sibling, PageTransitionKind.Fade ->
                fadeOut(tween(fadeOutMs, easing = exitCurve))
            PageTransitionKind.SharedElement ->
                fadeOut(tween(fadeOutMs, easing = exitCurve))
            PageTransitionKind.Stage ->
                fadeOut(tween(pageMs, easing = enterCurve)) +
                    scaleOut(
                        tween(pageMs, easing = enterCurve),
                        targetScale = PageTransitionDefaults.StageExitScale,
                    )
            PageTransitionKind.Push ->
                slideOutHorizontally(tween(pageMs, easing = enterCurve)) { width ->
                    -width / PageTransitionDefaults.PushParallaxDivisor
                }
        }
    }

    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when (kindOf()) {
            PageTransitionKind.Sibling, PageTransitionKind.Fade ->
                fadeIn(tween(fadeInMs, easing = enterCurve))
            PageTransitionKind.SharedElement ->
                fadeIn(tween(fadeInMs, easing = enterCurve))
            PageTransitionKind.Stage ->
                fadeIn(tween(pageMs, easing = enterCurve)) +
                    scaleIn(
                        tween(pageMs, easing = enterCurve),
                        initialScale = PageTransitionDefaults.StageExitScale,
                    )
            PageTransitionKind.Push ->
                slideInHorizontally(tween(pageMs, easing = enterCurve)) { width ->
                    -width / PageTransitionDefaults.PushParallaxDivisor
                }
        }
    }

    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when (kindOf()) {
            PageTransitionKind.Sibling, PageTransitionKind.Fade ->
                fadeOut(tween(fadeOutMs, easing = exitCurve))
            PageTransitionKind.SharedElement ->
                fadeOut(tween(fadeOutMs, easing = exitCurve))
            PageTransitionKind.Stage ->
                slideOutVertically(tween(pageMs, easing = enterCurve)) { height ->
                    height / PageTransitionDefaults.StageRiseDivisor
                }
            PageTransitionKind.Push ->
                slideOutHorizontally(tween(pageMs, easing = enterCurve)) { width -> width }
        }
    }

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.kindOf(): PageTransitionKind {
        if (pageMotion == PageMotion.Fade) return PageTransitionKind.Fade
        if (isSharedElementPair()) return PageTransitionKind.SharedElement
        if (isStagePair()) return PageTransitionKind.Stage
        val bothTopLevel = initialState.destination.topLevelIndex() >= 0 &&
            targetState.destination.topLevelIndex() >= 0
        return if (bothTopLevel) PageTransitionKind.Sibling else PageTransitionKind.Push
    }

    /** 详情页 ⇄ 播放页：播放页像舞台从下方升起，详情原地淡出微退 */
    private fun AnimatedContentTransitionScope<NavBackStackEntry>.isStagePair(): Boolean {
        val fromDetail = initialState.destination.hasRoute<DetailRoute>()
        val toDetail = targetState.destination.hasRoute<DetailRoute>()
        val fromPlayer = initialState.destination.hasRoute<PlayerRoute>()
        val toPlayer = targetState.destination.hasRoute<PlayerRoute>()
        return (fromDetail && toPlayer) || (fromPlayer && toDetail)
    }
}

/**
 * 共享元素转场的配对规则（唯一声明处）：页面只声明自己属于哪个「共享元素族」，
 * 哪些路由之间允许配对在这里统一判断。
 *
 * - **海报网格族**（首页动漫区、搜索结果、个人页收藏区、收藏完整页）彼此之间、以及与详情之间；
 *   同族之间是卡片同层展开 / 收起（例如首页 ⇄ 个人页收藏 tab）；
 * - **宽幅封面源**（搜索页热搜卡片）⇄ 详情；
 * - **搜索胶囊族**（首页搜索入口、搜索页顶栏、搜索结果顶栏）彼此之间；
 * - 其余路由组合一律不配对。
 *
 * 配对命中后页面本体走 [PageTransitionKind.SharedElement]（只交叉淡化），
 * 元素级运动由共享元素转场负责，节奏见 `SharedElementHost`。
 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.isSharedElementPair(): Boolean {
    val from = initialState.destination
    val to = targetState.destination
    val fromDetail = from.hasRoute<DetailRoute>()
    val toDetail = to.hasRoute<DetailRoute>()

    val fromCover = from.isCoverGridSurface()
    val toCover = to.isCoverGridSurface()
    val coverGridPair = (fromCover && toCover) ||
        (fromCover && toDetail) ||
        (fromDetail && toCover)

    val widePair = (from.hasRoute<SearchRoute>() && toDetail) ||
        (fromDetail && to.hasRoute<SearchRoute>())

    val pillPair = from.isSearchPillSurface() && to.isSearchPillSurface()

    return coverGridPair || widePair || pillPair
}

/** 海报网格族的页面：这些路由里的 `AnimeCard` 共用 `cover:<id>` 共享元素 key */
private fun NavDestination.isCoverGridSurface(): Boolean =
    hasRoute<HomeRoute>() ||
        hasRoute<SearchResultRoute>() ||
        hasRoute<ProfileRoute>() ||
        hasRoute<ProfileCollectRoute>()

/** 搜索胶囊族的页面：这些路由里的搜索框共用同一枚共享元素 key */
private fun NavDestination.isSearchPillSurface(): Boolean =
    hasRoute<HomeRoute>() ||
        hasRoute<SearchRoute>() ||
        hasRoute<SearchResultRoute>()
