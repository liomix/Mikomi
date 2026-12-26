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
import androidx.navigation.NavDestination.Companion.hasRoute
import com.liomix.mikomi.core.model.PageMotion
import com.liomix.mikomi.core.theme.Motion
import com.liomix.mikomi.feature.detail.DetailRoute
import com.liomix.mikomi.feature.home.HomeRoute
import com.liomix.mikomi.feature.player.PlayerRoute
import com.liomix.mikomi.feature.search.SearchRoute
import com.liomix.mikomi.feature.search.SearchResultRoute

/**
 * 页面转场的具名语义：按「从哪类页面到哪类页面」分流，不按某个具体页面写死。
 *
 * - [Push]：一级页 → 二级页、二级页之间（有层级关系）—— 带方向的轻推入/推出；
 * - [Tab]：一级页之间（平级）—— 只交叉淡入淡出，不带方向位移；
 * - [Cover]：任一封面入口（首页 / 搜索结果 ⇄ 详情，封面飞）或首页 ⇄ 搜索页（搜索框飞）——
 *   共享元素自己飞，页面本体只交叉淡入淡出，不抢共享元素的运动方向；
 * - [Stage]：详情页 ⇄ 播放页 —— 播放页像舞台从下方升起盖在详情之上，详情原地淡出微退；
 *   返回时播放页下沉退回、详情原地淡入归位；
 * - [Fade]：设置里选了「淡入淡出」时，所有切换统一走纯淡入淡出。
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

    /** 封面 / 搜索框的共享飞行对：首页与搜索、搜索结果 ⇄ 详情（封面飞），首页 ⇄ 搜索（搜索框飞） */
    private fun AnimatedContentTransitionScope<NavBackStackEntry>.isSharedFlightPair(): Boolean {
        val fromHome = initialState.destination.hasRoute<HomeRoute>()
        val toHome = targetState.destination.hasRoute<HomeRoute>()
        val fromDetail = initialState.destination.hasRoute<DetailRoute>()
        val toDetail = targetState.destination.hasRoute<DetailRoute>()
        val fromSearch = initialState.destination.hasRoute<SearchRoute>()
        val toSearch = targetState.destination.hasRoute<SearchRoute>()
        val fromSearchResult = initialState.destination.hasRoute<SearchResultRoute>()
        val toSearchResult = targetState.destination.hasRoute<SearchResultRoute>()
        return (fromHome && (toDetail || toSearch)) ||
            ((fromDetail || fromSearch) && toHome) ||
            ((fromSearch || fromSearchResult) && toDetail) ||
            (fromDetail && (toSearch || toSearchResult))
    }
}
