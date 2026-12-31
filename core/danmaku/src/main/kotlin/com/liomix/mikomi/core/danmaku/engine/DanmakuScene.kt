package com.liomix.mikomi.core.danmaku.engine

/**
 * 某一时刻的只读渲染帧：渲染层照着 [items] 画，不做任何时间推算或轨道判断。
 */
data class DanmakuScene(val items: List<DanmakuItem>) {

    val isEmpty: Boolean get() = items.isEmpty()

    companion object {
        val Empty = DanmakuScene(emptyList())
    }
}

/**
 * 一条已经定位好的待绘制弹幕。
 *
 * @param x 文本左边缘（px）
 * @param y 所在轨道上边缘（px）
 * @param width 文本宽度（px，来自引擎外部测量）
 * @param height 轨道高度（px）：绘制层据此把文本在轨道内垂直居中
 * @param textSizePx 本条实际字号（已叠加标准字号、设置字号缩放与条目自身字号）
 * @param color 文字颜色 0xRRGGBB
 */
data class DanmakuItem(
    val text: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val textSizePx: Float,
    val color: Int,
)
