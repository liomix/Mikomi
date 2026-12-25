package com.liomix.mikomi.core.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 区域入场的节奏：一组内容首次就绪时逐项淡入上浮的完整参数。
 *
 * 同一条管线（`rememberRegionEnter` / `staggeredReveal`）按场景选具名节奏：
 * 列表/网格里是很多小条目，要快而密；页面区块数量少、块面大，要一拍一拍更从容。
 * 调用方只声明用哪一种节奏，不自己拼毫秒数、位移和曲线。
 *
 * @param itemMs 单项自身的入场时长
 * @param staggerMs 相邻两项的错峰步长
 * @param windowMs 错峰起始延迟的封顶窗口，不随条目数继续拉长
 * @param shift 上浮位移
 * @param easing 单项淡入与上浮共用的减速曲线
 */
@Immutable
data class EnterRhythm(
    val itemMs: Int,
    val staggerMs: Int,
    val windowMs: Int,
    val shift: Dp,
    val easing: Easing,
)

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
 *   按场景选节奏变体，见 [listEnter] / [detailEnter]；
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
    /** 通用进入曲线：页面转场、抽屉、共享元素、尺寸展开共用的减速曲线 */
    val enterEasing: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f),
    /**
     * 列表 / 网格项的入场节奏：条目多，单项短、错峰密、上浮轻（同 `Theme.spacing.md`），
     * 整组在 [EnterRhythm.windowMs] 内排完，不因条目多越拖越长。
     */
    val listEnter: EnterRhythm = EnterRhythm(
        itemMs = 280,
        staggerMs = 32,
        windowMs = 240,
        shift = 12.dp,
        easing = enterEasing,
    ),
    /**
     * 详情页区块的入场节奏（事实行 / 概览段 / 悬浮按钮组）：从页面进入即起播，
     * 与封面飞行共用同一段窗口 —— 飞行期间内容已在逐项出现，落地时正好收尾。
     */
    val detailEnter: EnterRhythm = EnterRhythm(
        itemMs = 340,
        staggerMs = 80,
        windowMs = 160,
        shift = 12.dp,
        easing = enterEasing,
    ),
) {
    /**
     * 首页 → 详情的封面飞行时长：详情页区块入场与页面同起点，
     * 飞行覆盖 [detailEnter] 整段（当前 160 + 340 = 500ms），封面落地即入场完。
     */
    val coverEnterMs: Int
        get() = detailEnter.windowMs + detailEnter.itemMs

    companion object {
        val Default = Motion()
    }
}

val LocalMotion = staticCompositionLocalOf { Motion.Default }
