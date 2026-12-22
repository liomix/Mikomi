package com.liomix.mikomi.core.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.liomix.mikomi.core.theme.Theme

/**
 * 当前页面转场是否已经落定。
 *
 * 页面转场进行中由 `app` 导航层提供 `false`，区域入场会等它变 `true` 再开始 ——
 * 「同一时刻只做一次主入场」：页面级转场和页内区域入场不叠在一起播。
 * 没有导航宿主（预览、独立复用）时默认 `true`，直接按首帧就绪起播。
 */
val LocalPageTransitionSettled = staticCompositionLocalOf { true }

/**
 * 区域入场：[ready] 从 `false` 变 `true`（本屏主内容首次就绪）时，整组内容按错峰顺序入场一次。
 *
 * - 只播一次：`rememberSaveable` 记住已播过，分页追加、下拉刷新、返回、配置恢复都不重播；
 * - 进度 [progress] 是 0..1 的线性总进度，只在绘制阶段读（[staggeredReveal] 里换算每项进度），
 *   动画期间不重组、不重新布局；
 * - [finished] 播完后为 `true`，页面据此摘掉每项的入场图层，不让图层常驻；
 * - 页面转场未落定时不起播（[LocalPageTransitionSettled]）。
 */
@Stable
class RegionEnter internal constructor(
    private val clock: Animatable<Float, AnimationVector1D>,
    private val played: State<Boolean>,
) {
    /** 整组入场进度（0..1），供 [staggeredReveal] 在绘制阶段读取 */
    val progress: () -> Float = { clock.value }

    /** 是否已经播完（含恢复时已完成）：播完后页面可摘掉逐项入场图层 */
    val finished: Boolean get() = played.value
}

/**
 * 建一个区域入场时钟：整组总时长 = `enterWindowMs + enterMs`，线性推进；
 * 每项自身的延迟与曲线由 [staggeredReveal] 换算。
 *
 * @param ready 区域内容是否已经就绪（首次有数据）
 */
@Composable
fun rememberRegionEnter(ready: Boolean): RegionEnter {
    val motion = Theme.motion
    val totalMs = motion.enterWindowMs + motion.enterMs
    val settled = LocalPageTransitionSettled.current
    val played = rememberSaveable { mutableStateOf(false) }
    val clock = remember { Animatable(if (played.value) 1f else 0f) }
    LaunchedEffect(ready, settled, totalMs) {
        if (played.value || !ready || !settled) return@LaunchedEffect
        clock.snapTo(0f)
        clock.animateTo(1f, tween(durationMillis = totalMs, easing = LinearEasing))
        played.value = true
    }
    return remember(clock, played) { RegionEnter(clock, played) }
}

/**
 * 列表/网格项的顺序入场修饰符：淡入 + 轻微上浮（默认 12dp，取 `Theme.spacing.md`）。
 *
 * 整组共用同一个进度 [progress]（0..1，线性跑完整段总时长），每个条目按 [index] 错峰启动：
 * 相邻间隔 `Theme.motion.enterStaggerMs`，起始延迟封顶在 `Theme.motion.enterWindowMs`，
 * 单项自身用 `Theme.motion.enterMs` 与 `Theme.motion.enterEasing` 完成上浮淡入。
 * 总时长 = 窗口 + 单项时长；[progress] 已经在绘制阶段读取，这里在 `graphicsLayer`
 * 里再算本项进度，动画期间只更新图层属性，不触发重组、不触发重新布局。
 *
 * 单块区域（不分项）也能用：传 `index = 0` 即整块上浮淡入。
 * 传入的 [progress] 已经完成时（值为 1），本项直接是最终态，滑到就显示，不补播。
 *
 * @param index 本项在区域里的序号，决定错峰起点
 * @param progress 整组入场进度（0..1），必须从 0 线性走到 1
 */
@Composable
fun Modifier.staggeredReveal(
    index: Int,
    progress: () -> Float,
): Modifier {
    val motion = Theme.motion
    val shiftPx = with(LocalDensity.current) { Theme.spacing.md.toPx() }
    val delayMs = (index.coerceAtLeast(0) * motion.enterStaggerMs).coerceAtMost(motion.enterWindowMs)
    val totalMs = (motion.enterWindowMs + motion.enterMs).toFloat()
    val enterMs = motion.enterMs.toFloat()
    val easing = motion.enterEasing
    return graphicsLayer {
        val elapsed = progress().coerceIn(0f, 1f) * totalMs
        val local = ((elapsed - delayMs) / enterMs).coerceIn(0f, 1f)
        val eased = easing.transform(local)
        alpha = eased
        translationY = (1f - eased) * shiftPx
    }
}
