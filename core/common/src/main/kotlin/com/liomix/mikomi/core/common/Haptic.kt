package com.liomix.mikomi.core.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * 震动令牌：按「这次反馈想说什么」分档，而不是按力度分 ——
 * 力度由系统决定，我们能选的只有用哪一种系统反馈。
 *
 * - [Tick]：轻触。滑动吸附、分段控件落位这类跟手的细小确认；
 * - [Confirm]：确认。提交成功、操作完成 —— 比 Tick 明确，但不到长按的分量；
 * - [Toggle]：切换。开关翻转、选中项变化；
 * - [LongPress]：长按。进入编辑态、唤出菜单 —— 用户按住了一秒，需要知道「按住了」；
 * - [Reject]：失败。越界、操作不可用。**只有真的失败才用**，否则会退化成噪音。
 *
 * 全站只从 [rememberHaptic] 拿反馈，不要在页面里直接写 `HapticFeedbackType`：
 * 那样每加一个交互都要重新决定用哪一档，同一件事在不同页面还会震得不一样。
 */
enum class HapticToken {
    Tick,
    Confirm,
    Toggle,
    LongPress,
    Reject,
}

/** 令牌到平台反馈的映射：集中在一处，平台换了只改这张表 */
private val HapticToken.platform: HapticFeedbackType
    get() = when (this) {
        HapticToken.Tick -> HapticFeedbackType.SegmentTick
        HapticToken.Confirm -> HapticFeedbackType.Confirm
        HapticToken.Toggle -> HapticFeedbackType.ToggleOn
        HapticToken.LongPress -> HapticFeedbackType.LongPress
        HapticToken.Reject -> HapticFeedbackType.Reject
    }

/**
 * 取一个「按令牌震动」的回调。
 *
 * 用法：
 * ```
 * val haptic = rememberHaptic()
 * onLongClick = { haptic(HapticToken.LongPress); ... }
 * ```
 *
 * 返回的是函数而不是直接调用：调用点通常在事件回调里（不是 @Composable），
 * 把 `LocalHapticFeedback` 的读取留在组合期，回调里只做一次调用。
 */
@Composable
fun rememberHaptic(): (HapticToken) -> Unit {
    val feedback = LocalHapticFeedback.current
    return remember(feedback) {
        { token -> feedback.performHapticFeedback(token.platform) }
    }
}
