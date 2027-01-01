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
 * 同一条管线（`rememberRegionEnterState` / `staggeredReveal`）按场景选具名节奏：
 * 列表/网格里是很多小条目，要快而密；页面区块数量少、块面大，要一拍一拍更从容。
 * 调用方只声明用哪一种节奏，不自己拼毫秒数、位移和曲线。
 *
 * @param itemDurationMs 单项自身的入场时长
 * @param staggerDelayMs 相邻两项的错峰延迟步长
 * @param staggerCapMs 错峰起始延迟的封顶值，不随条目数继续拉长
 * @param riseDistance 上浮位移
 * @param easing 单项淡入与上浮共用的减速曲线
 */
@Immutable
data class EnterRhythm(
    val itemDurationMs: Int,
    val staggerDelayMs: Int,
    val staggerCapMs: Int,
    val riseDistance: Dp,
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
 * ## 动效系统（全 App 同一套）
 * - **L1 页面转场**（`app` 的 `PageTransitions`）：跨路由页面的**入场 + 退场成对运动**；
 *   按路由关系分 Push 整页滑动 / Sibling 交叉淡化 / SharedElement 共享元素配对页淡化 /
 *   Stage 播放升起 / Fade 全局淡化，返回反向重演。
 *   方向性位移（Push / Stage）两页共用 `pageMs`、整页不透明地一进一退；
 *   非方向性淡化进入用 `standardMs` + `enterEasing`（减速落位），退场用 `exitMs` + `exitEasing`（加速清出）。
 * - **L2 区域入场**（`core:component` 的 `rememberRegionEnterState` / `staggeredReveal`）：
 *   页面内首次就绪的列表、网格或区块按 `listEnter` / `detailEnter` 错峰淡入上浮，**只做入场、只播一次**，
 *   不做退场；默认等 L1 落定，详情用 `EnterStart.WithPageTransition` 随页面转场起播。
 * - **L3 页内组件动效**（`core:component-pro`）：只收**两类**由组件自身状态触发、可反复、
 *   且跨页共用同一套语义的局部过渡 ——
 *   - **分页切换**（`TabPager`）：同一页里标签切换的**双向连续运动** —— 内容区跟随指示器连续位置
 *     做方向轻移 + 淡入淡出，拖动跟手、松手 / 点击由同一弹簧落位，不另开时钟、不重播 L2；
 *   - **内容增删**（`DeleteTarget` / `DeleteState` + `animateGridItemMotion`）：删除条目时先粉碎成尘，
 *     尘粒一起飞就把占位高度按 `standardMs` 收拢到 0，其余条目立刻补位滑上来（网格换列 / 换行由
 *     `animateGridItemMotion` 的 placement 补上，fadeIn 取 `quickMs`、fadeOut 取 `exitMs`）；高度归零且尘粒落定后才摘数据。
 * - **共享元素转场**（`core:component-pro` 的 `motion` 包）：跨页共享元素连续变形，按内容与归属分四族 ——
 *   封面 Cover（整块 `sharedElement`）、横幅 Banner / 标题 Title / 搜索框 SearchBox（边界 `sharedBounds` + 末段换画）。
 *   四族共用 [sharedElementMs]（前进 / 返回对称）与末段 `quickMs` 换画，节奏归族不归页面；
 *   命中配对时 L1 页面本体只做 SharedElement 淡化，与元素同拍落定。
 * - **其余页内动效不立层，在各自组件内实现**：浮层显隐（`AlertDialog` / `BottomSheet` / `SideSheet` /
 *   `Popup` / `Toast`）、展开收起、滚动联动、跟手吸附、控件微反馈（开关 / 按下 / 选中）各归组件；
 *   专属特效（`Shatter` 尘化、日夜擦除 `revealMs` / `revealEasing`）同样各自持有。它们只复用这里的
 *   `quickMs` / `standardMs` 令牌，不进 L3、不加层级。
 * 原则：同一时刻只做一次主入场；跨页与组件内时长曲线都从这里取值，新场景第二次出现再提炼令牌。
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
     * L1 方向性整页位移时长（Push / Stage）：新旧两页在同一个时长里一进一退，先到的一方不会让页面露出底。
     */
    val pageMs: Int = 300,
    /**
     * 非方向性页面淡出时长：比入场短一档。退场页快速让出，新页还在减速落位时旧页已经把空间交出来，
     * 不会出现两页长时间半透明叠影。
     */
    val exitMs: Int = 200,
    /** 页面退场曲线：加速清出（与进入的减速落位相反） */
    val exitEasing: Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f),
    /**
     * 列表 / 网格项的入场节奏：条目多，单项短、错峰密、上浮轻（同 `Theme.spacing.md`），
     * 整组在 [EnterRhythm.staggerCapMs] + [EnterRhythm.itemDurationMs] 内排完，不因条目多越拖越长。
     */
    val listEnter: EnterRhythm = EnterRhythm(
        itemDurationMs = 280,
        staggerDelayMs = 32,
        staggerCapMs = 240,
        riseDistance = 12.dp,
        easing = enterEasing,
    ),
    /**
     * 详情页区块的入场节奏（事实行 / 概览段 / 悬浮按钮组）：随页面转场同时起播，
     * 整组窗口（`staggerCapMs + itemDurationMs = 300`）与共享元素落点 [sharedElementMs] 对齐，落地时内容正好收尾。
     */
    val detailEnter: EnterRhythm = EnterRhythm(
        itemDurationMs = 220,
        staggerDelayMs = 40,
        staggerCapMs = 80,
        riseDistance = 12.dp,
        easing = enterEasing,
    ),
) {
    /**
     * 共享元素转场时长：四族（封面 / 横幅 / 标题 / 搜索框）共用，前进与返回同一时值同一条曲线。
     * 与详情区块入场的整组窗口、配对页面的淡入同拍，落地即内容收尾。
     */
    val sharedElementMs: Int = 300

    companion object {
        val Default = Motion()
    }
}

val LocalMotion = staticCompositionLocalOf { Motion.Default }
