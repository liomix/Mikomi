package com.liomix.mikomi.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Immutable
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import com.liomix.mikomi.core.model.PageMotion
import com.liomix.mikomi.core.theme.Motion
import com.liomix.mikomi.feature.detail.DetailRoute
import com.liomix.mikomi.feature.home.HomeRoute

/**
 * 页面转场的具名语义：按「从哪类页面到哪类页面」分流，不按某个具体页面写死。
 *
 * - [Push]：一级页 → 二级页、二级页之间（有层级关系）—— 带方向的轻推入/推出；
 * - [Tab]：一级页之间（平级）—— 只交叉淡入淡出，不带方向位移；
 * - [Cover]：首页 ⇄ 详情页 —— 入场封面自己飞，页面只交叉淡入淡出；
 * - [Fade]：设置里选了「淡入淡出」时，所有切换统一走纯淡入淡出。
 */
private enum class PageTransitionKind { Push, Tab, Cover, Fade }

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
 * - 平级切换：交叉淡入淡出，没有方向暗示，底栏保持不动。
 */
@Immutable
class PageTransitions(motion: Motion, private val pageMotion: PageMotion) {
    private val durationMs: Int = motion.standardMs
    private val easing: Easing = motion.enterEasing

    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when (kindOf()) {
            PageTransitionKind.Tab, PageTransitionKind.Cover, PageTransitionKind.Fade ->
                fadeIn(tween(durationMs, easing = easing))
            PageTransitionKind.Push -> fadeIn(tween(durationMs, easing = easing)) +
                slideInHorizontally(tween(durationMs, easing = easing)) { width -> width / 6 }
        }
    }

    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when (kindOf()) {
            PageTransitionKind.Tab, PageTransitionKind.Cover, PageTransitionKind.Fade ->
                fadeOut(tween(durationMs, easing = easing))
            PageTransitionKind.Push -> fadeOut(tween(durationMs, easing = easing)) +
                slideOutHorizontally(tween(durationMs, easing = easing)) { width -> -width / 8 }
        }
    }

    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when (kindOf()) {
            PageTransitionKind.Tab, PageTransitionKind.Cover, PageTransitionKind.Fade ->
                fadeIn(tween(durationMs, easing = easing))
            PageTransitionKind.Push -> fadeIn(tween(durationMs, easing = easing)) +
                slideInHorizontally(tween(durationMs, easing = easing)) { width -> -width / 8 }
        }
    }

    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when (kindOf()) {
            PageTransitionKind.Tab, PageTransitionKind.Cover, PageTransitionKind.Fade ->
                fadeOut(tween(durationMs, easing = easing))
            PageTransitionKind.Push -> fadeOut(tween(durationMs, easing = easing)) +
                slideOutHorizontally(tween(durationMs, easing = easing)) { width -> width / 6 }
        }
    }

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.kindOf(): PageTransitionKind {
        if (pageMotion == PageMotion.Fade) return PageTransitionKind.Fade
        if (isCoverPair()) return PageTransitionKind.Cover
        val bothTopLevel = initialState.destination.topLevelIndex() >= 0 &&
            targetState.destination.topLevelIndex() >= 0
        return if (bothTopLevel) PageTransitionKind.Tab else PageTransitionKind.Push
    }

    /** 首页 ⇄ 详情页：封面走共享元素自己飞，页面本身只交叉淡入淡出 */
    private fun AnimatedContentTransitionScope<NavBackStackEntry>.isCoverPair(): Boolean {
        val fromHome = initialState.destination.hasRoute<HomeRoute>()
        val toHome = targetState.destination.hasRoute<HomeRoute>()
        val fromDetail = initialState.destination.hasRoute<DetailRoute>()
        val toDetail = targetState.destination.hasRoute<DetailRoute>()
        return (fromHome && toDetail) || (fromDetail && toHome)
    }
}
