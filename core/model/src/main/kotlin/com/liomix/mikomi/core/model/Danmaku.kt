package com.liomix.mikomi.core.model

/** 弹幕标准字号百分比：100 即标准字号，大号 / 小号弹幕按相对比例折算 */
const val DefaultDanmakuFontSize = 100

/** 弹幕默认颜色：白色（0xRRGGBB） */
const val DefaultDanmakuColor = 0xFFFFFF

/** 弹幕显示方式：决定运动方式与排布区域 */
enum class DanmakuMode {
    /** 从右向左滚过画面 */
    Scroll,

    /** 固定在画面顶部，短时停留 */
    Top,

    /** 固定在画面底部，短时停留 */
    Bottom,
}

/**
 * 一条弹幕（与具体来源无关的领域模型）。
 *
 * @param id 来源内唯一标识：去重与屏蔽定位用
 * @param timeMs 相对视频起点的出现时刻（毫秒）
 * @param mode 显示方式
 * @param text 文本内容
 * @param color 文字颜色，0xRRGGBB
 * @param fontSize 字号百分比：100 = 标准字号
 */
data class Danmaku(
    val id: Long,
    val timeMs: Long,
    val mode: DanmakuMode,
    val text: String,
    val color: Int = DefaultDanmakuColor,
    val fontSize: Int = DefaultDanmakuFontSize,
)
