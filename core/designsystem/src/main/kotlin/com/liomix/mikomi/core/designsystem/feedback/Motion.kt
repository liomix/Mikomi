package com.liomix.mikomi.core.designsystem.feedback

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 动效令牌：只放时长与曲线这些数值。
 *
 * 不放任何过渡实现（`AnimatedVisibility` 怎么配、位移还是淡入都归使用处）——
 * 设计系统只回答「多快、什么曲线」，具体页面要位移还是淡由使用的地方自己写。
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
    companion object {
        val Default = Motion()
    }
}

val LocalMotion = staticCompositionLocalOf { Motion.Default }
