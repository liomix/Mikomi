package com.liomix.mikomi.core.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.liomix.mikomi.core.designsystem.Theme

/**
 * 列表/网格项的顺序入场修饰符：淡入 + 轻微上浮（默认 12dp，取 `Theme.spacing.md`）。
 *
 * 整组共用同一个进度 [progress]（0..1，线性跑完整段总时长），每个条目按 [index] 错峰启动：
 * 相邻间隔 `Theme.motion.enterStaggerMs`，起始延迟封顶在 `Theme.motion.enterWindowMs`，
 * 单项自身用 `Theme.motion.enterMs` 与 `Theme.motion.enterEasing` 完成上浮淡入。
 * 总时长 = 窗口 + 单项时长；[progress] 已经在绘制阶段读取，这里在 `graphicsLayer`
 * 里再算本项进度，动画期间只更新图层属性，不触发重组、不触发重新布局。
 *
 * 传入的 [progress] 已经完成时（值为 1），本项直接是最终态，滑到就显示，不补播。
 *
 * @param index 本项在列表里的序号，决定错峰起点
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
