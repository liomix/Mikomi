package com.liomix.mikomi.core.componentpro.danmaku

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.LruCache
import com.liomix.mikomi.core.danmaku.engine.DanmakuItem
import com.liomix.mikomi.core.danmaku.engine.DanmakuScene
import kotlin.math.roundToInt

/**
 * 弹幕绘制器：持有画布用的画笔与文本宽度缓存，只负责把引擎产出的 [DanmakuScene] 画出来。
 *
 * 文字统一走「黑色描边 + 填色」两层：视频底子明暗不定，纯色字会在亮画面上糊掉。
 * 描边宽度随字号等比缩放，透明度和颜色来自每条弹幕自身，组件只负责把 0..1 的
 * 全局弹幕不透明度乘进 alpha。
 */
internal class DanmakuRenderer {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    /** 文本宽度缓存：文本 + 字号为键，引擎只在弹幕入场时测一次，同一句重复弹幕直接命中 */
    private val widthCache = LruCache<String, Float>(WidthCacheSize)

    /** 测量文本宽度（px）：引擎排版与轨道分配的唯一宽度来源 */
    fun measureWidth(text: String, textSizePx: Float): Float {
        val key = "$textSizePx:$text"
        widthCache.get(key)?.let { return it }
        fillPaint.textSize = textSizePx
        val width = fillPaint.measureText(text)
        widthCache.put(key, width)
        return width
    }

    /**
     * 把一帧场景画到画布上。
     *
     * @param canvas 目标画布（Compose 原生画布）
     * @param scene 引擎算好的当前帧
     * @param opacity 全局不透明度 0..1
     */
    fun draw(canvas: Canvas, scene: DanmakuScene, opacity: Float) {
        if (scene.isEmpty) return
        val alpha = (opacity.coerceIn(0f, 1f) * 255f).roundToInt()
        if (alpha <= 0) return
        scene.items.forEach { item -> drawItem(canvas, item, alpha) }
    }

    private fun drawItem(canvas: Canvas, item: DanmakuItem, alpha: Int) {
        val textSize = item.textSizePx
        fillPaint.textSize = textSize
        strokePaint.textSize = textSize
        strokePaint.strokeWidth = (textSize * StrokeWidthRatio).coerceAtLeast(MinStrokeWidthPx)
        // 弹幕颜色是 0xRRGGBB，补上本次绘制的 alpha 通道
        fillPaint.color = (item.color and 0x00FFFFFF) or (alpha shl 24)
        // 描边固定纯黑，只带透明度
        strokePaint.color = alpha shl 24
        // 文本基线：把字身垂直居中在轨道内（轨道高由引擎按字号留白给出）
        val baseline = item.y + item.height / 2f - (fillPaint.ascent() + fillPaint.descent()) / 2f
        canvas.drawText(item.text, item.x, baseline, strokePaint)
        canvas.drawText(item.text, item.x, baseline, fillPaint)
    }

    private companion object {
        const val WidthCacheSize = 512

        /** 描边宽度相对字号的占比 */
        const val StrokeWidthRatio = 0.09f

        /** 极小字号下描边至少保证可见 */
        const val MinStrokeWidthPx = 1.5f
    }
}
