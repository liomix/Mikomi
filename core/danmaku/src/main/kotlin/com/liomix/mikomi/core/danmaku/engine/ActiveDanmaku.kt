package com.liomix.mikomi.core.danmaku.engine

import com.liomix.mikomi.core.danmaku.layout.DanmakuLayoutSpec
import com.liomix.mikomi.core.danmaku.layout.FixedDanmakuDurationMs
import com.liomix.mikomi.core.model.Danmaku
import com.liomix.mikomi.core.model.DanmakuMode

/**
 * 正在屏上的一条弹幕：入场时一次性确定轨道与宽度，之后位置只随当前时间推算。
 *
 * 位置不是逐帧累加的：滚动弹幕按「入场时刻 + 速度」直接算横坐标，暂停 / 拖动后换时间也不会漂移。
 */
internal class ActiveDanmaku(
    val danmaku: Danmaku,
    val width: Float,
    val lane: Int,
) {

    /** 入场时刻取弹幕自身时间戳：同帧补入多条时，轨迹仍按真实时间错开 */
    val enterMs: Long get() = danmaku.timeMs

    /** 是否已经离开画面（滚动弹幕完全滑出左缘 / 固定弹幕停留到时） */
    fun isExpired(nowMs: Long, spec: DanmakuLayoutSpec): Boolean = when (danmaku.mode) {
        DanmakuMode.Scroll -> (nowMs - enterMs) * spec.scrollSpeed >= spec.viewportWidth + width
        DanmakuMode.Top, DanmakuMode.Bottom -> nowMs - enterMs >= FixedDanmakuDurationMs
    }

    /** 生成当前时刻的绘制条目 */
    fun toItem(nowMs: Long, spec: DanmakuLayoutSpec): DanmakuItem {
        val x = when (danmaku.mode) {
            DanmakuMode.Scroll -> spec.viewportWidth - (nowMs - enterMs) * spec.scrollSpeed
            DanmakuMode.Top, DanmakuMode.Bottom -> (spec.viewportWidth - width) / 2f
        }
        return DanmakuItem(
            text = danmaku.text,
            x = x,
            y = lane * spec.laneHeight,
            width = width,
            height = spec.laneHeight,
            textSizePx = spec.textSizeFor(danmaku),
            color = danmaku.color,
        )
    }
}
