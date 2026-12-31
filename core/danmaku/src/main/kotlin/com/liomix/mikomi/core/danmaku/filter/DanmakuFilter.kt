package com.liomix.mikomi.core.danmaku.filter

import com.liomix.mikomi.core.model.Danmaku
import com.liomix.mikomi.core.model.DanmakuMode
import com.liomix.mikomi.core.model.DanmakuSettings

/**
 * 弹幕过滤：按全局设置筛掉不该显示的弹幕，只在装载时间轴时做一次，运行时不重复判断。
 *
 * - 类型开关：滚动 / 顶部 / 底部三类分别开关；
 * - 屏蔽词：文本包含任一屏蔽词就不显示（忽略大小写，空白词忽略）。
 */
object DanmakuFilter {

    fun apply(danmaku: List<Danmaku>, settings: DanmakuSettings): List<Danmaku> {
        val blocked = settings.blockedWords.map { it.trim() }.filter { it.isNotEmpty() }
        return danmaku.filter { item ->
            val modeVisible = when (item.mode) {
                DanmakuMode.Scroll -> settings.showScroll
                DanmakuMode.Top -> settings.showTop
                DanmakuMode.Bottom -> settings.showBottom
            }
            modeVisible && (blocked.isEmpty() || blocked.none { item.text.contains(it, ignoreCase = true) })
        }
    }
}
