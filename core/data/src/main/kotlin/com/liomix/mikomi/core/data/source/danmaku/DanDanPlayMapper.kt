package com.liomix.mikomi.core.data.source.danmaku

import com.liomix.mikomi.core.model.Danmaku
import com.liomix.mikomi.core.model.DanmakuMode
import com.liomix.mikomi.core.model.DefaultDanmakuColor
import com.liomix.mikomi.core.model.DefaultDanmakuFontSize
import com.liomix.mikomi.core.network.danmaku.dto.CommentDto
import kotlin.math.roundToLong

/**
 * 弹弹play 弹幕原文 → 领域模型。
 *
 * `p` 字段为逗号分隔的「出现时间(秒),模式,颜色,用户ID」，本映射只依赖前两段与颜色：
 * - 时间：秒 → 毫秒，负数或无法解析的条目丢弃；
 * - 模式：1/2/3/6 统一按滚动（含历史变体与逆向滚动），4 = 底部，5 = 顶部；其余（7 高级弹幕、
 *   8 代码弹幕等带自定义位置的脚本弹幕）不显示；
 * - 颜色：取低 24 位（0xRRGGBB），缺失或非法时退回默认白色；
 * - 弹弹play 不携带字号，统一用标准字号；
 * - 空白文本丢弃。
 */
internal fun CommentDto.toDanmaku(): Danmaku? {
    val parts = p.split(',')
    if (parts.size < 3) return null
    val seconds = parts[0].trim().toDoubleOrNull() ?: return null
    if (seconds < 0.0) return null
    val mode = parts[1].trim().toIntOrNull()?.toDanmakuMode() ?: return null
    if (m.isBlank()) return null
    val color = parts[2].trim().toIntOrNull()?.let { it and 0xFFFFFF } ?: DefaultDanmakuColor
    return Danmaku(
        id = cid,
        timeMs = (seconds * 1_000.0).roundToLong(),
        mode = mode,
        text = m,
        color = color,
        fontSize = DefaultDanmakuFontSize,
    )
}

private fun Int.toDanmakuMode(): DanmakuMode? = when (this) {
    1, 2, 3, 6 -> DanmakuMode.Scroll
    4 -> DanmakuMode.Bottom
    5 -> DanmakuMode.Top
    else -> null
}
