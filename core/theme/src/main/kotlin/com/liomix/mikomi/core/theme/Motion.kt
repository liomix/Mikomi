package com.liomix.mikomi.core.theme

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
 *
 * ## 入场动效系统里的归口（只放跨页必须一致的值，组件特有规则留在组件里）
 * - 页面转场（`app` 导航层统一配置）：`standardMs` + `enterEasing`；
 * - 区域入场（页内内容块首次就绪，见 `core:component` 的 `rememberRegionEnter` / `staggeredReveal`）：
 *   `enterMs` / `enterStaggerMs` / `enterWindowMs` / `enterEasing`；
 * - 控件显隐与微反馈（组件自身）：`quickMs` / `standardMs`；
 * - 日夜擦除（独立特效）：`revealMs` / `revealEasing`。
 * 新场景出现第二次同类需求再提炼正式令牌，不为单个特例提前加值。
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
    /** 列表入场：每一项从下方轻微上浮的时长 */
    val enterMs: Int = 280,
    /** 列表入场：相邻两项的错峰步长 */
    val enterStaggerMs: Int = 32,
    /** 列表入场：错峰起始延迟的封顶窗口，不随条目数继续拉长 */
    val enterWindowMs: Int = 240,
    /** 列表入场：上浮减速曲线（快起慢停） */
    val enterEasing: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f),
) {
    companion object {
        val Default = Motion()
    }
}

val LocalMotion = staticCompositionLocalOf { Motion.Default }
