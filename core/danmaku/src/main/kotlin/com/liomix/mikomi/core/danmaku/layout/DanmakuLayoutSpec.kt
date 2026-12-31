package com.liomix.mikomi.core.danmaku.layout

import com.liomix.mikomi.core.model.Danmaku
import com.liomix.mikomi.core.model.DanmakuDisplayArea
import com.liomix.mikomi.core.model.DanmakuSettings
import com.liomix.mikomi.core.model.DefaultDanmakuFontSize
import com.liomix.mikomi.core.model.MaxDanmakuFontScale
import com.liomix.mikomi.core.model.MaxDanmakuSpeedScale
import com.liomix.mikomi.core.model.MinDanmakuFontScale
import com.liomix.mikomi.core.model.MinDanmakuSpeedScale
import kotlin.math.roundToInt

/** 顶部 / 底部固定弹幕在屏上停留的时长（毫秒） */
internal const val FixedDanmakuDurationMs = 4_000L

/**
 * 弹幕排版几何：把视口尺寸、标准字号与弹幕设置换算成引擎需要的轨道参数。
 *
 * 所有尺寸都是像素（px）；dp / sp 到像素的换算与系统字体缩放由 UI 层负责，这里只做排版数学。
 * 轨道数由显示区域与行高决定：显示区域限制弹幕能占用的顶部画面高度，轨道自上而下排列在其中。
 *
 * @param viewportWidth 视口宽（px）
 * @param viewportHeight 视口高（px）
 * @param textSizePx 标准字号（`Danmaku.fontSize = 100`）对应的文本像素大小
 * @param scrollDurationMs 滚动弹幕横穿整个视口宽度所需的时长（毫秒）
 * @param displayArea 弹幕可用显示区域
 */
data class DanmakuLayoutSpec(
    val viewportWidth: Float,
    val viewportHeight: Float,
    val textSizePx: Float,
    val scrollDurationMs: Long,
    val displayArea: DanmakuDisplayArea,
) {

    /** 单行轨道高度：字号加上下留白，相邻两行文字不贴在一起 */
    val laneHeight: Float get() = (textSizePx * LaneHeightRatio).coerceAtLeast(1f)

    /** 可用轨道数：显示区域高度按行高均分，至少一行 */
    val laneCount: Int get() = ((viewportHeight * displayArea.fraction) / laneHeight).toInt().coerceAtLeast(1)

    /** 滚动速度（px/ms）：同一屏宽下速度倍率越高，走完全程耗时越短 */
    val scrollSpeed: Float get() = viewportWidth / scrollDurationMs.coerceAtLeast(1L)

    /** 同一轨道上相邻两条滚动弹幕之间的水平间距（px） */
    val laneGap: Float get() = textSizePx * LaneGapRatio

    /** 某条弹幕的实际字号（px）：标准字号按条目自身字号百分比折算 */
    fun textSizeFor(danmaku: Danmaku): Float =
        textSizePx * danmaku.fontSize / DefaultDanmakuFontSize

    companion object {
        /** 轨道高与标准字号之比 */
        private const val LaneHeightRatio = 1.35f

        /** 同轨道水平间距与标准字号之比 */
        private const val LaneGapRatio = 0.8f

        /** 标准速度（倍率 100）下滚完整屏的基准时长 */
        private const val BaseScrollDurationMs = 8_000L

        /**
         * 由页面实际视口与全局弹幕设置生成几何：
         * 标准字号乘字号缩放；滚动时长按速度倍率等比缩短；显示区域决定可用轨道高度。
         */
        fun from(
            viewportWidthPx: Float,
            viewportHeightPx: Float,
            standardTextSizePx: Float,
            settings: DanmakuSettings,
        ): DanmakuLayoutSpec {
            val fontScale = settings.fontScale.coerceIn(MinDanmakuFontScale, MaxDanmakuFontScale)
            val speedScale = settings.speedScale.coerceIn(MinDanmakuSpeedScale, MaxDanmakuSpeedScale)
            return DanmakuLayoutSpec(
                viewportWidth = viewportWidthPx,
                viewportHeight = viewportHeightPx,
                textSizePx = (standardTextSizePx * fontScale / 100f).coerceAtLeast(1f),
                scrollDurationMs = (BaseScrollDurationMs * 100f / speedScale).roundToInt().toLong(),
                displayArea = settings.displayArea,
            )
        }
    }
}
