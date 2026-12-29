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
 * 页面转场的具名语义：按「从哪类页面到哪类页面」分流，不按某个具体页面写死。
 *
 * - [Push]：一级页 → 二级页、二级页之间（有层级关系）—— 带方向的轻推入/推出；
 * - [Tab]：一级页之间（平级）—— 只交叉淡入淡出，不带方向位移；
 * - [Cover]：共享元素配对页 —— 任一封面入口（首页 / 搜索结果 / 个人页收藏区 / 收藏完整页 ⇄ 详情，封面飞）、
 *   首页 ⇄ 搜索页（搜索框飞）、个人页收藏预览 ⇄ 完整收藏页（同一批海报卡片飞行展开）；
 *   共享元素自己飞，页面本体只交叉淡入淡出，不抢共享元素的运动方向；
 * - [Stage]：详情页 ⇄ 播放页 —— 播放页像舞台从下方升起盖在详情之上，详情原地淡出微退；
 *   返回时播放页下沉退回、详情原地淡入归位；
 * - [Fade]：设置里选了「淡入淡出」时，所有切换统一走纯淡入淡出。
 */
    /**
     * 共享元素配对页（与哪一页共享由飞行族决定，见 [isSharedFlightPair]）：
     * 共享元素自己飞，页面本体只交叉淡入淡出，不抢共享元素的运动方向。
     */
    private enum class PageTransitionKind { Push, Tab, Cover, Stage, Fade }

/**
 * 默认页面转场系统：全 App 唯一一处配置（挂在 `NavHost` 上），页面自己不写任何转场。
 *
 * 时长与曲线取 [Motion] 的跨页令牌：`standardMs` + `enterEasing`。
 * 浏览器式「从卡片展开」这类特殊共享转场以后作为第三种具名语义接在同一分流里，
 * 不绕开这里另写一套。
 *
 * 视觉口径：
 * - 层级进入：新页从右侧轻推入（位移约屏宽 1/6）并淡入，旧页向左微移（约 1/8）并淡出；
 * - 返回：完全逆过程（旧页回到左侧、当前页退回右侧）；
 * - 平级切换：交叉淡入淡出，没有方向暗示，底栏保持不动；
 * - 详情 ⇄ 播放：播放页从下方升起（约屏高 1/10）并淡入，详情原地淡出微缩 0.98；
 *   返回反向（播放页下沉退出、详情原地淡入归位）—— 纵向「升 / 退」符合「进入观看舞台」的语义，
 *   也不与横向层级的 Push 混淆。
 */
@Immutable
class PageTransitions(motion: Motion, private val pageMotion: PageMotion) {
    private val durationMs: Int = motion.standardMs
    private val easing: Easing = motion.enterEasing

    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when (kindOf()) {
            PageTransitionKind.Tab, PageTransitionKind.Cover, PageTransitionKind.Fade ->
                fadeIn(tween(durationMs, easing = easing))
            PageTransitionKind.Stage -> fadeIn(tween(durationMs, easing = easing)) +
                slideInVertically(tween(durationMs, easing = easing)) { height -> height / 10 }
            PageTransitionKind.Push -> fadeIn(tween(durationMs, easing = easing)) +
                slideInHorizontally(tween(durationMs, easing = easing)) { width -> width / 6 }
        }
    }

    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when (kindOf()) {
            PageTransitionKind.Tab, PageTransitionKind.Cover, PageTransitionKind.Fade ->
                fadeOut(tween(durationMs, easing = easing))
            PageTransitionKind.Stage -> fadeOut(tween(durationMs, easing = easing)) +
                scaleOut(tween(durationMs, easing = easing), targetScale = StageExitScale)
            PageTransitionKind.Push -> fadeOut(tween(durationMs, easing = easing)) +
                slideOutHorizontally(tween(durationMs, easing = easing)) { width -> -width / 8 }
        }
    }

    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when (kindOf()) {
            PageTransitionKind.Tab, PageTransitionKind.Cover, PageTransitionKind.Fade ->
                fadeIn(tween(durationMs, easing = easing))
            PageTransitionKind.Stage -> fadeIn(tween(durationMs, easing = easing)) +
                scaleIn(tween(durationMs, easing = easing), initialScale = StageExitScale)
            PageTransitionKind.Push -> fadeIn(tween(durationMs, easing = easing)) +
                slideInHorizontally(tween(durationMs, easing = easing)) { width -> -width / 8 }
        }
    }

    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when (kindOf()) {
            PageTransitionKind.Tab, PageTransitionKind.Cover, PageTransitionKind.Fade ->
                fadeOut(tween(durationMs, easing = easing))
            PageTransitionKind.Stage -> fadeOut(tween(durationMs, easing = easing)) +
                slideOutVertically(tween(durationMs, easing = easing)) { height -> height / 10 }
            PageTransitionKind.Push -> fadeOut(tween(durationMs, easing = easing)) +
                slideOutHorizontally(tween(durationMs, easing = easing)) { width -> width / 6 }
        }
    }

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.kindOf(): PageTransitionKind {
        if (pageMotion == PageMotion.Fade) return PageTransitionKind.Fade
        if (isSharedFlightPair()) return PageTransitionKind.Cover
        if (isStagePair()) return PageTransitionKind.Stage
        val bothTopLevel = initialState.destination.topLevelIndex() >= 0 &&
            targetState.destination.topLevelIndex() >= 0
        return if (bothTopLevel) PageTransitionKind.Tab else PageTransitionKind.Push
    }

    /** 详情页 ⇄ 播放页：播放页像舞台从下方升起，详情原地淡出微退 */
    private fun AnimatedContentTransitionScope<NavBackStackEntry>.isStagePair(): Boolean {
        val fromDetail = initialState.destination.hasRoute<DetailRoute>()
        val toDetail = targetState.destination.hasRoute<DetailRoute>()
        val fromPlayer = initialState.destination.hasRoute<PlayerRoute>()
        val toPlayer = targetState.destination.hasRoute<PlayerRoute>()
        return (fromDetail && toPlayer) || (fromPlayer && toDetail)
    }

    /** 详情退后 / 归位时的轻微缩放：只退一点，不露出底边又不失纵深 */
    private companion object {
        const val StageExitScale = 0.98f
    }

/**
 * 共享飞行配对规则（唯一声明处）：
 *
 * 页面只声明自己属于哪个「飞行面」，配对矩阵统一在这里判：
 * - **海报网格族**（首页动漫区、搜索结果、个人页收藏区、收藏完整页）彼此之间以及与详情之间可飞；
 *   同族之间是卡片同层展开 / 收起（如 首页 ⇄ 个人页收藏 tab）；
 * - **宽幅封面源**（搜索页热搜卡片）⇄ 详情可飞；
 * - **搜索胶囊族**（首页搜索入口、搜索页顶栏、搜索结果顶栏）彼此可飞；
 * - 其余路由组合一律不配对。
 *
 * 配对命中后页面本体走 [PageTransitionKind.Cover] 纯交叉淡化，共享元素自己飞；
 * 进入详情时详情页的 `SharedFlightHost(coverEntry = true)` 负责展开时长 `coverEnterMs`，
 * 返回与同层飞行都是 `standardMs`（见 `SharedFlightHost`）。
 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.isSharedFlightPair(): Boolean {
    val from = initialState.destination
    val to = targetState.destination
    val fromDetail = from.hasRoute<DetailRoute>()
    val toDetail = to.hasRoute<DetailRoute>()

    // 海报网格族：彼此同层配对；与详情互为展开 / 收回配对
    val fromPoster = from.isPosterGridSurface()
    val toPoster = to.isPosterGridSurface()
    val posterPair = (fromPoster && toPoster) ||
        (fromPoster && toDetail) ||
        (fromDetail && toPoster)

    // 宽幅封面源 ⇄ 详情（热搜卡片；轮播在首页，已由海报网格族覆盖）
    val widePair = (from.hasRoute<SearchRoute>() && toDetail) ||
        (fromDetail && to.hasRoute<SearchRoute>())

    // 搜索胶囊族：首页入口 / 搜索页 / 搜索结果页共用同一枚胶囊 key
    val pillPair = from.isSearchPillSurface() && to.isSearchPillSurface()

    return posterPair || widePair || pillPair
}

/** 海报网格飞行面：这些路由里的 `AnimeCard` 共用 `poster:<id>` key */
private fun NavDestination.isPosterGridSurface(): Boolean =
    hasRoute<HomeRoute>() ||
        hasRoute<SearchResultRoute>() ||
        hasRoute<ProfileRoute>() ||
        hasRoute<ProfileCollectRoute>()

/** 搜索胶囊飞行面：这些路由里的搜索框共用同一枚胶囊 key */
private fun NavDestination.isSearchPillSurface(): Boolean =
    hasRoute<HomeRoute>() ||
        hasRoute<SearchRoute>() ||
        hasRoute<SearchResultRoute>()
}
