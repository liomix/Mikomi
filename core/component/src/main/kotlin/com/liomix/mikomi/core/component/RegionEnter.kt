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
import com.liomix.mikomi.core.theme.EnterRhythm
import com.liomix.mikomi.core.theme.Theme

/**
 * L1 页面转场是否已经落定：给 L2 区域入场判断何时可以起播。
 *
 * 页面转场（L1）进行中由 `app` 导航层提供 `false`，区域入场会等它变 `true` 再开始 ——
 * 「同一时刻只做一次主入场」：页面级转场和页内区域入场不叠在一起播。
 * 没有导航宿主（预览、独立复用）时默认 `true`，直接按首帧就绪起播。
 * 页内组件动效（L3：`TabPager` 的分页切换、`DeleteTarget` 的内容增删）不走这里：
 * 前者只做内容区方向轻移，后者只收拢占位，都不重播区域入场。
 */
val LocalPageTransitionSettled = staticCompositionLocalOf { true }

/** 区域入场的起播时机：等页面转场落定后再播，或随页面转场同时起播（与共享封面转场同窗） */
enum class EnterStart {
    /** 默认：等 L1 页面转场落定（当前页 RESUMED）后再播，避免两次主入场重叠 */
    AfterPageTransition,

    /** 与 L1 页面转场同时起播：详情这类需要随页面转场立即开始的区域用 */
    WithPageTransition,
}

/**
 * L2 区域入场：**只做入场，不做退场**。
 *
 * [ready] 从 `false` 变 `true`（本屏主内容首次就绪）时，整组内容按错峰顺序揭示一次；
 * 列表增删、刷新、排序、切 tab、返回重进都不重播；内容退场交给 L1 页面转场或 L3
 * （分页切换 / 删除收拢补位）承载，
 * 不会为了播退场拖住数据移除或留下幽灵节点。
 *
 * - 只播一次：`rememberSaveable` 记住已播过，分页追加、下拉刷新、返回、配置恢复都不重播；
 * - 进度 [progress] 是 0..1 的线性总进度，只在绘制阶段读（[staggeredReveal] 里换算每项进度），
 *   动画期间不重组、不重新布局；
 * - [finished] 播完后为 `true`，[staggeredReveal] 据此摘掉每项的入场图层，不让图层常驻；
 * - 节奏由创建时钟时选定的 [EnterRhythm] 决定，条目只跟着时钟走、不再各自算时长；
 * - 页面转场未落定时不起播（[LocalPageTransitionSettled]，[EnterStart.WithPageTransition] 可显式跳过）。
 */
@Stable
class RegionEnterState internal constructor(
    private val clock: Animatable<Float, AnimationVector1D>,
    private val hasPlayed: State<Boolean>,
    internal val rhythm: EnterRhythm,
) {
    /** 整组入场进度（0..1），供 [staggeredReveal] 在绘制阶段读取 */
    val progress: () -> Float = { clock.value }

    /** 是否已经播完（含恢复时已完成）：播完后不再挂逐项入场图层 */
    val finished: Boolean get() = hasPlayed.value
}

/**
 * 建一个区域入场时钟：整组总时长 = 节奏的 `staggerCapMs + itemDurationMs`，线性推进；
 * 每项自身的延迟与曲线由 [staggeredReveal] 按同一份节奏换算。
 *
 * @param ready 区域内容是否已经就绪（首次有数据）
 * @param rhythm 入场节奏：列表/网格项用默认的 `listEnter`，页面区块传 `detailEnter`
 * @param start 起播时机：默认等页面转场落定；详情这类随页面转场同时起播的场景用 [EnterStart.WithPageTransition]
 */
@Composable
fun rememberRegionEnterState(
    ready: Boolean,
    rhythm: EnterRhythm = Theme.motion.listEnter,
    start: EnterStart = EnterStart.AfterPageTransition,
): RegionEnterState {
    val totalDurationMs = rhythm.staggerCapMs + rhythm.itemDurationMs
    val settled = LocalPageTransitionSettled.current
    val startAllowed = start == EnterStart.WithPageTransition || settled
    val hasPlayed = rememberSaveable { mutableStateOf(false) }
    val clock = remember { Animatable(if (hasPlayed.value) 1f else 0f) }
    LaunchedEffect(ready, startAllowed, totalDurationMs) {
        if (hasPlayed.value || !ready || !startAllowed) return@LaunchedEffect
        clock.snapTo(0f)
        clock.animateTo(1f, tween(durationMillis = totalDurationMs, easing = LinearEasing))
        hasPlayed.value = true
    }
    return remember(clock, hasPlayed, rhythm) { RegionEnterState(clock, hasPlayed, rhythm) }
}

/**
 * 区域入场的条目修饰符：淡入 + 上浮，延迟与时长全部取自区域时钟携带的 [EnterRhythm]。
 *
 * 整组共用同一个进度 [RegionEnterState.progress]（0..1，线性跑完整段总时长），每个条目按 [index] 错峰启动：
 * 相邻间隔 `rhythm.staggerDelayMs`，起始延迟封顶在 `rhythm.staggerCapMs`，
 * 单项自身用 `rhythm.itemDurationMs` 与 `rhythm.easing` 完成上浮淡入。进度在
 * `graphicsLayer` 里读取，动画期间只更新图层属性，不触发重组、不触发重新布局。
 *
 * 单块区域（不分项）也能用：传 `index = 0` 即整块上浮淡入。
 * 播完后（[RegionEnterState.finished]）返回原修饰符，不再挂入场图层。
 *
 * @param index 本项在区域里的序号，决定错峰起点
 * @param enter 区域入场时钟，节奏与进度都跟着它走
 */
@Composable
fun Modifier.staggeredReveal(
    index: Int,
    enter: RegionEnterState,
): Modifier = if (enter.finished) this else staggeredRevealLayer(index, enter.rhythm, enter.progress)

@Composable
private fun Modifier.staggeredRevealLayer(
    index: Int,
    rhythm: EnterRhythm,
    progress: () -> Float,
): Modifier {
    val risePx = with(LocalDensity.current) { rhythm.riseDistance.toPx() }
    val startDelayMs = (index.coerceAtLeast(0) * rhythm.staggerDelayMs).coerceAtMost(rhythm.staggerCapMs)
    val totalDurationMs = (rhythm.staggerCapMs + rhythm.itemDurationMs).toFloat()
    val itemDurationMs = rhythm.itemDurationMs.toFloat()
    val easing = rhythm.easing
    return graphicsLayer {
        val elapsed = progress().coerceIn(0f, 1f) * totalDurationMs
        val local = ((elapsed - startDelayMs) / itemDurationMs).coerceIn(0f, 1f)
        val eased = easing.transform(local)
        alpha = eased
        translationY = (1f - eased) * risePx
    }
}
