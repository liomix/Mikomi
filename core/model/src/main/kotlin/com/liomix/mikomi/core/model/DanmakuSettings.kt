package com.liomix.mikomi.core.model

/** 弹幕不透明度范围与默认值（百分比）：最低一档仍能看清弹幕 */
const val MinDanmakuOpacity = 20
const val MaxDanmakuOpacity = 100
const val DefaultDanmakuOpacity = 100

/** 弹幕字号缩放百分比：100 为标准字号 */
const val MinDanmakuFontScale = 50
const val MaxDanmakuFontScale = 200
const val DefaultDanmakuFontScale = 100

/** 滚动弹幕速度倍率百分比：100 为标准速度 */
const val MinDanmakuSpeedScale = 50
const val MaxDanmakuSpeedScale = 200
const val DefaultDanmakuSpeedScale = 100

/** 弹幕垂直显示区域：限制弹幕占用的画面高度，超出的轨道不再使用 */
enum class DanmakuDisplayArea(val fraction: Float, val label: String) {
    Quarter(0.25f, "1/4 屏"),
    Half(0.5f, "半屏"),
    Full(1f, "全屏"),
}

/**
 * 弹幕全局设置：播放页开关、播放器内的弹幕设置面板与设置页共用这一份事实。
 *
 * 数值项一律用百分比整数存，持久化与主题的透明度设置同一套口径，不经浮点漂移。
 *
 * @param enabled 弹幕总开关
 * @param opacity 不透明度 0..100
 * @param fontScale 字号缩放百分比，100 为标准字号
 * @param speedScale 滚动速度倍率百分比，100 为标准速度
 * @param displayArea 弹幕可占用的画面高度
 * @param showScroll 是否显示滚动弹幕
 * @param showTop 是否显示顶部固定弹幕
 * @param showBottom 是否显示底部固定弹幕
 * @param blockedWords 屏蔽词：文本包含任一词语的弹幕不显示（忽略大小写）
 */
data class DanmakuSettings(
    val enabled: Boolean = true,
    val opacity: Int = DefaultDanmakuOpacity,
    val fontScale: Int = DefaultDanmakuFontScale,
    val speedScale: Int = DefaultDanmakuSpeedScale,
    val displayArea: DanmakuDisplayArea = DanmakuDisplayArea.Full,
    val showScroll: Boolean = true,
    val showTop: Boolean = true,
    val showBottom: Boolean = true,
    val blockedWords: List<String> = emptyList(),
)
