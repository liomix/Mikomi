package com.liomix.mikomi.core.componentpro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.liomix.mikomi.core.component.AlertDialog
import com.liomix.mikomi.core.component.AlertType
import com.liomix.mikomi.core.component.rememberHaptic
import com.liomix.mikomi.core.theme.HapticToken

/** 一次待确认的删除请求：单条与批量共用同一套弹窗与粉碎流程 */
internal data class DeleteRequest(
    val ids: List<String>,
    val title: String,
    val confirmText: String,
    val anchor: Offset,
    val onDeleted: () -> Unit,
)

/**
 * 删除动作的 Pro 状态控制器：统一「确认弹窗 → 粉碎 → 真正删除」整条生命周期。
 *
 * - 单条删除由 [requestSingle] 触发：先发长按震动，再在触控点上方弹确认框；
 * - 批量删除由 [requestBatch] 触发：多选状态归页面管理，确认框居中弹出；
 * - 确认后只粉碎当前已挂载的 [DeleteTarget]；不可见 / 未挂载的条目直接视为完成，
 *   全部收尾后统一调用 `onDeleted`，不会因为滚出屏幕而卡住删除；
 * - 同一时间只受理一个请求，粉碎进行中重复触发直接忽略。
 *
 * 页面只声明「删哪些 id + 文案 + 完成后做什么」，不持有弹窗与粉碎状态。
 */
@Stable
class DeleteState internal constructor(
    private val haptic: (HapticToken) -> Unit,
) {
    /** 当前待确认请求；null 表示不在确认态 */
    internal var confirming by mutableStateOf<DeleteRequest?>(null)
        private set

    /** 最近一次请求：确认 / 取消后保留，供弹窗退场动画期间继续显示原文案与锚点 */
    internal var dialogRequest by mutableStateOf<DeleteRequest?>(null)
        private set

    private var active: DeleteRequest? = null
    private val remaining = mutableSetOf<String>()
    private val targets = mutableMapOf<String, ShatterState>()

    /** 是否正在确认或粉碎中 */
    val isBusy: Boolean get() = confirming != null || active != null

    /**
     * 请求删除单条：触发长按震动并在 [anchor]（窗口坐标）上方弹确认框。
     *
     * @param id 条目 id，对应 [DeleteTarget] 的 [id]
     * @param title 确认框标题（按具体语义写，如「删除」「取消收藏」）
     * @param anchor 长按触控点窗口坐标；默认居中
     * @param confirmText 确认按钮文案
     * @param onDeleted 粉碎完成（或无需粉碎）后回调：在这里真正删数据 / 清多选 / 弹 Toast
     */
    fun requestSingle(
        id: String,
        title: String,
        anchor: Offset = Offset.Unspecified,
        confirmText: String = "删除",
        onDeleted: () -> Unit,
    ) {
        if (isBusy) return
        haptic(HapticToken.LongPress)
        show(DeleteRequest(listOf(id), title, confirmText, anchor, onDeleted))
    }

    /**
     * 请求批量删除：多选集合由页面维护，确认框居中弹出。
     *
     * @param ids 待删除条目 id 集合
     * @param title 确认框标题
     * @param confirmText 确认按钮文案
     * @param onDeleted 全部粉碎完成后回调：在这里真正删数据 / 清多选 / 弹 Toast
     */
    fun requestBatch(
        ids: Collection<String>,
        title: String,
        confirmText: String = "删除",
        onDeleted: () -> Unit,
    ) {
        if (ids.isEmpty() || isBusy) return
        show(DeleteRequest(ids.toList(), title, confirmText, Offset.Unspecified, onDeleted))
    }

    private fun show(request: DeleteRequest) {
        dialogRequest = request
        confirming = request
    }

    internal fun dismiss() {
        confirming = null
    }

    internal fun confirm() {
        val request = confirming ?: return
        confirming = null
        active = request
        remaining.clear()
        remaining.addAll(request.ids)
        // 已挂载的目标交给 Shatter 播动画；不可见的直接算完成，避免批次卡死
        val done = request.ids.filter { id ->
            val target = targets[id]
            target == null || !target.shatter()
        }
        remaining.removeAll(done.toSet())
        if (remaining.isEmpty()) finish()
    }

    internal fun register(id: String, shatter: ShatterState) {
        targets[id] = shatter
    }

    internal fun unregister(id: String, shatter: ShatterState) {
        if (targets[id] === shatter) targets.remove(id)
        // 正在粉碎的条目滚出屏幕 / 被外部移除时也按完成计
        if (active != null && remaining.remove(id) && remaining.isEmpty()) finish()
    }

    internal fun onShattered(id: String) {
        if (active == null) return
        if (remaining.remove(id) && remaining.isEmpty()) finish()
    }

    private fun finish() {
        val request = active ?: return
        active = null
        remaining.clear()
        request.onDeleted()
    }
}

/** 建一份删除控制器：弹窗、粉碎与震动共用同一份状态 */
@Composable
fun rememberDeleteState(): DeleteState {
    val haptic = rememberHaptic()
    return remember(haptic) { DeleteState(haptic) }
}

/**
 * 绑定单个可删除条目的粉碎外壳：外层尺寸由 [content] 决定。
 *
 * 同一个 [id] 在列表中只应出现一个；[Shatter] 只负责视觉粉碎，
 * 数据移除统一由 [DeleteState] 在所有目标完成后回调。
 */
@Composable
fun DeleteTarget(
    state: DeleteState,
    id: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shatter = rememberShatterState()
    DisposableEffect(state, id) {
        state.register(id, shatter)
        onDispose { state.unregister(id, shatter) }
    }
    Shatter(
        state = shatter,
        onShattered = { state.onShattered(id) },
        modifier = modifier,
        content = content,
    )
}

/**
 * 删除确认弹窗：由 [DeleteState] 驱动，放在页面任意位置一次即可。
 * 文案、锚点与确认按钮都来自最近一次请求；确认 / 取消后保留请求以便弹窗完整退场。
 */
@Composable
fun DeleteDialog(state: DeleteState) {
    val request = state.dialogRequest ?: return
    AlertDialog(
        visible = state.confirming != null,
        type = AlertType.Error,
        title = request.title,
        anchor = request.anchor,
        onDismissRequest = state::dismiss,
        confirmText = request.confirmText,
        onConfirm = state::confirm,
        dismissText = "取消",
        onDismissAction = state::dismiss,
    )
}
