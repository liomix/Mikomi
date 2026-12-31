package com.liomix.mikomi.core.danmaku.layout

import kotlin.math.ceil

/**
 * 弹幕轨道分配器：维护每条轨道的占用时间，为滚动与固定弹幕挑选互不重叠的轨道。
 *
 * 同一轮播放里所有滚动弹幕速度相同、不会追尾，所以只需保证新弹幕入场前，同轨道上一条
 * 已经整条进入屏幕并留出水平间距；固定弹幕占用整段停留时长，期间该轨道不再分给其他弹幕。
 * 滚动与固定共用同一套轨道，避免顶部 / 底部弹幕压住滚过的文字。
 *
 * 没有可用轨道时返回 -1（由引擎丢弃该条）：宁可少一条，也不让两条文字叠在一起。
 */
internal class DanmakuTrackAllocator(
    private val layout: DanmakuLayoutSpec,
) {

    private val laneCount = layout.laneCount

    /** 每条轨道上一条滚动弹幕完全进入并留足间距的时刻（ms） */
    private val scrollFreeAtMs = LongArray(laneCount)

    /** 每条轨道上固定弹幕占用的结束时刻（ms） */
    private val fixedUntilMs = LongArray(laneCount)

    fun reset() {
        scrollFreeAtMs.fill(0L)
        fixedUntilMs.fill(0L)
    }

    /** 为滚动弹幕分配轨道：自上而下取第一条空闲轨道；无可用返回 -1 */
    fun allocateScroll(nowMs: Long, widthPx: Float): Int {
        val speed = layout.scrollSpeed
        for (lane in 0 until laneCount) {
            if (!isFree(lane, nowMs)) continue
            // 上一条尾部完全进入后再等一个水平间距，才允许同轨道下一条入场
            val spanMs = ceil((widthPx + layout.laneGap) / speed).toLong()
            scrollFreeAtMs[lane] = nowMs + spanMs
            return lane
        }
        return -1
    }

    /** 为固定弹幕分配轨道：顶部自上而下、底部自下而上取第一条空闲轨道；无可用返回 -1 */
    fun allocateFixed(nowMs: Long, bottom: Boolean): Int {
        val lanes = if (bottom) (laneCount - 1 downTo 0) else (0 until laneCount)
        for (lane in lanes) {
            if (!isFree(lane, nowMs)) continue
            fixedUntilMs[lane] = nowMs + FixedDanmakuDurationMs
            return lane
        }
        return -1
    }

    private fun isFree(lane: Int, nowMs: Long): Boolean =
        scrollFreeAtMs[lane] <= nowMs && fixedUntilMs[lane] <= nowMs
}
