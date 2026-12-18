package com.liomix.mikomi.core.designsystem.feedback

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
 * 设计系统只放这组令牌；令牌到平台 `HapticFeedbackType` 的映射与 `performHapticFeedback`
 * 的调用属于实现，写在真正要用震动的组件/页面里，这里不提供执行入口。
 */
enum class HapticToken {
    Tick,
    Confirm,
    Toggle,
    LongPress,
    Reject,
}
