package com.liomix.mikomi.core.designsystem

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 动效令牌：时长与曲线。
 *
 * 只放「跨页面都得一样」的数：过渡的节奏一旦各页自定，同一件事在不同页面会快慢不一。
 * 局部微动（某个按钮按下的缩放）不必进来 —— 那种只影响一个组件，写在组件里更近。
 *
 * 曲线用 `CubicBezierEasing` 而不是 `FastOutSlowIn` 这类预置名字：
 * 预置曲线改版本会变，写死控制点才是可复现的。
 */
@Immutable
data class Motion(
    /**
     * 日夜切换的圆形擦除。
     *
     * Telegram 用 400ms；这里放慢到 560 —— 半径要扫过整屏，400ms 下边缘走得太快，
     * 几乎看不出是「从图标长出来」的。
     */
    val revealMs: Int = 560,
    /** 圆形擦除的缓动：Telegram `Easings.easeInOutQuad` 的同一组控制点 */
    val revealEasing: Easing = CubicBezierEasing(0.455f, 0.03f, 0.515f, 0.955f),
    /** 即时反馈：开关、选中态、按下态 */
    val quickMs: Int = 160,
    /** 默认过渡：页面内元素位移、尺寸变化 */
    val standardMs: Int = 240,
) {
    /**
     * 浮层从下方进来：**只有位移，没有淡**。
     *
     * 不是偷懒，是这个项目的浮层都带投影，而投影和 alpha 图层的边界天生冲突：
     * 淡入要离屏图层，投影却画在节点边界之外，落进去就会被逐帧裁切（表现为直角边或闪烁）。
     * 位移走的是 `SlideModifier`（布局偏移），不建图层，投影原样跟手。
     *
     * 所以「浮层怎么出现」在令牌这一层就定死成滑 —— 页面和组件都拿这两条，
     * 不会有人自己配出 `fadeIn` 再踩一次。确实需要淡的（比如提示条），
     * 那不是用这两条，而是把投影拎到动画图层外面单独做动画。
     */
    fun enterFromBottom(): EnterTransition = slideInVertically(tween(standardMs)) { it }

    /** 与其对应：[enterFromBottom] 的说法在这里同样成立 */
    fun exitToBottom(): ExitTransition = slideOutVertically(tween(standardMs)) { it }

    companion object {
        val Default = Motion()
    }
}

val LocalMotion = staticCompositionLocalOf { Motion.Default }
