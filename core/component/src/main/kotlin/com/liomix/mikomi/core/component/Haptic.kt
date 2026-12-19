package com.liomix.mikomi.core.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.liomix.mikomi.core.designsystem.feedback.HapticToken

/**
 * 震动令牌到平台反馈的映射：设计系统只存令牌，落地实现收在基本组件这一层，
 * 上层组件和页面不再各自写 `when`，换平台或调映射只改这一处。
 */
private val HapticToken.platform: HapticFeedbackType
    get() = when (this) {
        HapticToken.Tick -> HapticFeedbackType.SegmentTick
        HapticToken.Confirm -> HapticFeedbackType.Confirm
        HapticToken.Toggle -> HapticFeedbackType.ToggleOn
        HapticToken.LongPress -> HapticFeedbackType.LongPress
        HapticToken.Reject -> HapticFeedbackType.Reject
    }

/**
 * 取一个「按令牌震动」的回调，供组件与页面调用 [HapticToken] 语义档位。
 *
 * 用法：
 * ```
 * val haptic = rememberHaptic()
 * ...
 * onArmed = { haptic(HapticToken.Tick) }
 * ```
 *
 * 返回函数而不是自己触发：调用点通常在事件回调里（不是 `@Composable`），
 * 组合期只读一次 [LocalHapticFeedback]，回调里只做一次平台调用。
 *
 * 只在**状态变化的那一刻**调（如越过阈值、开关翻转），不要在绘制阶段逐帧读取时调，
 * 否则会变成连续震动。
 */
@Composable
fun rememberHaptic(): (HapticToken) -> Unit {
    val feedback = LocalHapticFeedback.current
    return remember(feedback) { { token -> feedback.performHapticFeedback(token.platform) } }
}
