package com.liomix.mikomi.core.danmaku.engine

import com.liomix.mikomi.core.danmaku.layout.DanmakuLayoutSpec
import com.liomix.mikomi.core.danmaku.layout.DanmakuTrackAllocator
import com.liomix.mikomi.core.danmaku.timeline.DanmakuTimeline
import com.liomix.mikomi.core.model.Danmaku
import com.liomix.mikomi.core.model.DanmakuMode

/**
 * 弹幕引擎：唯一运行时入口，把「时间轴 + 当前时间」推进成当前时刻的 [DanmakuScene]。
 *
 * 渲染层每帧只做两件事：按当前设置 [update] 排版几何、把当前播放时间交给 [advance]。
 * 引擎内部负责：从时间轴取新入场弹幕、测量宽度、分配轨道、剔除离场弹幕、按时间算出位置。
 *
 * 时间约定：
 * - [load] 之后第一次 [advance] 只把那个时刻当作起点，不补放此前的历史弹幕；
 * - 时间倒退或单帧向前跳变超过 [SeekJumpThresholdMs] 视为拖动进度：清屏并从新位置重新起步；
 * - 暂停时不调用 [advance]，恢复后时间连续，弹幕原地继续走。
 *
 * @param measureWidth 测量文本宽度的外部实现（px）：引擎保持纯 Kotlin，由渲染层用实际字体测量
 */
class DanmakuEngine(
    private val measureWidth: (text: String, textSizePx: Float) -> Float,
) {

    private var timeline: DanmakuTimeline = DanmakuTimeline.Empty
    private var layout: DanmakuLayoutSpec? = null
    private var allocator: DanmakuTrackAllocator? = null
    private val active = ArrayList<ActiveDanmaku>()

    private var started = false
    private var cursorMs = 0L

    /** 换一份时间轴（切集 / 重新匹配到弹幕）：清空运行态，下一次 [advance] 从当时时间重新起步 */
    fun load(timeline: DanmakuTimeline) {
        this.timeline = timeline
        active.clear()
        allocator?.reset()
        started = false
    }

    /**
     * 更新排版几何（视口尺寸变化，或字号 / 速度 / 显示区域设置变化）。
     *
     * 正在飞的弹幕位置是按旧几何算的，直接清屏，从当前时间继续下一批，不补历史。
     */
    fun update(layout: DanmakuLayoutSpec) {
        if (layout == this.layout) return
        this.layout = layout
        allocator = DanmakuTrackAllocator(layout)
        active.clear()
    }

    /** 推进到 [timeMs]（毫秒，视频时间）并返回该时刻的场景 */
    fun advance(timeMs: Long): DanmakuScene {
        val spec = layout ?: return DanmakuScene.Empty
        val tracks = allocator ?: return DanmakuScene.Empty
        if (spec.viewportWidth <= 0f || spec.viewportHeight <= 0f) return DanmakuScene.Empty
        val now = timeMs.coerceAtLeast(0L)
        if (!started) {
            started = true
            cursorMs = now
        } else if (now < cursorMs || now - cursorMs > SeekJumpThresholdMs) {
            // 时间倒流或大幅前跳：清屏并从新位置重新起步
            active.clear()
            tracks.reset()
            cursorMs = now
        }
        if (now > cursorMs) {
            timeline.window(cursorMs + 1, now).forEach { spawn(it, spec, tracks) }
            cursorMs = now
        }
        if (active.isNotEmpty()) active.removeAll { it.isExpired(now, spec) }
        if (active.isEmpty()) return DanmakuScene.Empty
        return DanmakuScene(active.map { it.toItem(now, spec) })
    }

    private fun spawn(danmaku: Danmaku, spec: DanmakuLayoutSpec, tracks: DanmakuTrackAllocator) {
        val width = measureWidth(danmaku.text, spec.textSizeFor(danmaku)).coerceAtLeast(0f)
        val lane = when (danmaku.mode) {
            DanmakuMode.Scroll -> tracks.allocateScroll(danmaku.timeMs, width)
            DanmakuMode.Top -> tracks.allocateFixed(danmaku.timeMs, bottom = false)
            DanmakuMode.Bottom -> tracks.allocateFixed(danmaku.timeMs, bottom = true)
        }
        if (lane < 0) return
        active.add(ActiveDanmaku(danmaku, width, lane))
    }

    private companion object {
        /** 单帧时间间隔超过它就当作拖动进度，而不是正常帧步进 */
        const val SeekJumpThresholdMs = 1_000L
    }
}
