package com.liomix.mikomi.core.componentpro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import com.liomix.mikomi.core.component.AlertDialog
import com.liomix.mikomi.core.component.AlertType
import com.liomix.mikomi.core.component.rememberHaptic
import com.liomix.mikomi.core.componentpro.motion.animateGridItemMotion
import com.liomix.mikomi.core.componentpro.shatter.BatchParticleBudget
import com.liomix.mikomi.core.componentpro.shatter.Shatter
import com.liomix.mikomi.core.componentpro.shatter.ShatterState
import com.liomix.mikomi.core.componentpro.shatter.ShatterStyle
import com.liomix.mikomi.core.theme.HapticToken
import com.liomix.mikomi.core.theme.Theme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 一次待确认的删除请求：单条与批量共用同一套弹窗与粉碎流程 */
internal data class DeleteRequest(
    val ids: List<String>,
    val title: String,
    val confirmText: String,
    val anchor: Offset,
    val onDeleted: () -> Unit,
)

/**
 * 单个删除前要不要先弹确认框：由删除动作的语义决定，调用方在入口显式声明。
 *
 * - [Confirm]：先弹错误态确认框，确认后才尘化（不可逆、又没有专门删除手势的条目，如长按取消收藏）；
 * - [Immediate]：不弹窗，震动后直接尘化（长按本身就是删除手势的小件，如搜索历史标签）。
 *
 * 两种方式走同一条删除管线：同样登记目标、平分批粒子预算、尘化、收拢占位并统一结算 `onDeleted`。
 */
enum class DeleteConfirm {
    Confirm,
    Immediate,
}

/**
 * 删除动作的 Pro 状态控制器：统一「确认弹窗 → 粉碎 → 收拢占位 → 真正删除」整条生命周期。
 *
 * - 单条删除由 [requestSingle] 触发：先发长按震动，再按 [DeleteConfirm] 弹确认框（默认）
 *   或直接尘化（[DeleteConfirm.Immediate]，长按本身就是删除手势的小件）；
 * - 批量删除由 [requestBatch] 触发：多选状态归页面管理，确认框居中弹出；
 * - 确认后只处理当前已挂载的 [DeleteTarget]（先粉碎成尘，尘粒刚起飞就把占位高度收拢到 0，
 *   让后面的条目立刻逐帧滑上来）；不可见 / 未挂载的条目直接视为完成，
 *   全部收尾后统一调用 `onDeleted`，不会因为滚出屏幕而卡住删除；
 * - 批量时本批参与播放的目标平分 [BatchParticleBudget]（同屏十几项一起飞也不会超预算），
 *   单项删除不受影响，仍按样式上限；
 * - 同一时间只受理一个请求，粉碎进行中重复触发直接忽略。
 *
 * 页面只声明「删哪些 id + 文案 + 完成后做什么」，不持有弹窗与粉碎状态。
 */
@Stable
class DeleteState internal constructor(
    private val haptic: (HapticToken) -> Unit,
) {
    /** 当前待确认请求；null 表示不在确认态 */
    internal var pendingConfirmation by mutableStateOf<DeleteRequest?>(null)
        private set

    /** 最近一次请求：确认 / 取消后保留，供弹窗退场动画期间继续显示原文案与锚点 */
    internal var dialogRequest by mutableStateOf<DeleteRequest?>(null)
        private set

    private var activeRequest: DeleteRequest? = null
    private val pendingIds = mutableSetOf<String>()
    private val shatterTargets = mutableMapOf<String, ShatterState>()

    /** 是否正在确认或粉碎中 */
    val isBusy: Boolean get() = pendingConfirmation != null || activeRequest != null

    /**
     * 请求删除单条：触发长按震动；按 [confirm] 决定先弹确认框还是直接尘化。
     *
     * @param id 条目 id，对应 [DeleteTarget] 的 [id]
     * @param title 确认框标题（按具体语义写，如「删除」「取消收藏」）；[DeleteConfirm.Immediate] 时不用
     * @param anchor 长按触控点窗口坐标；默认居中；[DeleteConfirm.Immediate] 时不用
     * @param confirmText 确认按钮文案；[DeleteConfirm.Immediate] 时不用
     * @param confirm 确认方式：默认弹确认框，[DeleteConfirm.Immediate] 直接尘化
     * @param onDeleted 粉碎并收拢占位完成（或无需处理）后回调：在这里真正删数据 / 清多选 / 弹 Toast
     */
    fun requestSingle(
        id: String,
        title: String = "删除",
        anchor: Offset = Offset.Unspecified,
        confirmText: String = "删除",
        confirm: DeleteConfirm = DeleteConfirm.Confirm,
        onDeleted: () -> Unit,
    ) {
        if (isBusy) return
        haptic(HapticToken.LongPress)
        val request = DeleteRequest(listOf(id), title, confirmText, anchor, onDeleted)
        if (confirm == DeleteConfirm.Immediate) {
            // 手势本身就是确认：不弹窗，请求直接进入执行态
            beginDelete(request)
        } else {
            dialogRequest = request
            pendingConfirmation = request
        }
    }

    /**
     * 请求批量删除：多选集合由页面维护，确认框居中弹出。
     *
     * @param ids 待删除条目 id 集合
     * @param title 确认框标题
     * @param confirmText 确认按钮文案
     * @param onDeleted 全部粉碎并收拢占位完成后回调：在这里真正删数据 / 清多选 / 弹 Toast
     */
    fun requestBatch(
        ids: Collection<String>,
        title: String,
        confirmText: String = "删除",
        onDeleted: () -> Unit,
    ) {
        if (ids.isEmpty() || isBusy) return
        showConfirmDialog(DeleteRequest(ids.toList(), title, confirmText, Offset.Unspecified, onDeleted))
    }

    private fun showConfirmDialog(request: DeleteRequest) {
        dialogRequest = request
        pendingConfirmation = request
    }

    internal fun dismiss() {
        pendingConfirmation = null
    }

    internal fun confirm() {
        val request = pendingConfirmation ?: return
        pendingConfirmation = null
        beginDelete(request)
    }

    /** 把请求交给已挂载的目标开始尘化；不可见 / 未挂载的条目直接算完成，避免批次卡死 */
    private fun beginDelete(request: DeleteRequest) {
        activeRequest = request
        pendingIds.clear()
        pendingIds.addAll(request.ids)
        // 同批一起起的尘化按实际参与的目标数平分总预算，单项时预算高于样式上限即不生效
        val mounted = request.ids.mapNotNull { shatterTargets[it] }
        val particleLimit = if (mounted.isEmpty()) null else BatchParticleBudget / mounted.size
        val finishedImmediately = request.ids.filter { id ->
            val target = shatterTargets[id]
            target == null || !target.shatter(particleLimit = particleLimit)
        }
        pendingIds.removeAll(finishedImmediately.toSet())
        if (pendingIds.isEmpty()) finishActiveRequest()
    }

    internal fun register(id: String, shatter: ShatterState) {
        shatterTargets[id] = shatter
    }

    internal fun unregister(id: String, shatter: ShatterState) {
        if (shatterTargets[id] === shatter) shatterTargets.remove(id)
        // 正在粉碎的条目滚出屏幕 / 被外部移除时也按完成计
        if (activeRequest != null && pendingIds.remove(id) && pendingIds.isEmpty()) finishActiveRequest()
    }

    internal fun onShattered(id: String) {
        if (activeRequest == null) return
        if (pendingIds.remove(id) && pendingIds.isEmpty()) finishActiveRequest()
    }

    private fun finishActiveRequest() {
        val request = activeRequest ?: return
        activeRequest = null
        pendingIds.clear()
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
 * L3 页内组件动效 · 内容增删（删除侧）：绑定单个可删除条目的删除外壳，外层尺寸由 [content] 决定。
 * 纵向让位由这里负责，网格的换列 / 换行由调用方套上 [animateGridItemMotion] 补位。
 *
 * 生命周期：粉碎成尘 → **尘粒刚起飞占位就开始收拢** → 尘埃落定且高度归零后通知 [DeleteState]。
 * 列表不等尘化播完才让位：尘粒一开始飘，占位高度就用 [Theme.motion.standardMs] 收拢到 0，
 * 后面的条目立刻滑上来，尘埃继续在让出的空间上方飘散；中间不会出现一块空槽干等。
 * 收拢后的节点高度为 0 但仍保留内容、不裁剪子节点，粉碎动画不会因让位被提前拆掉；
 * 收拢完高度已归零，之后摘数据那一帧布局没有位移，不会跳。收拢期的触摸拦截由 [Shatter] 统一承担。
 *
 * 尘粒层级由页面骨架统一提供的 `ShatterHost` 管：页面里的列表 / 网格不再各自包宿主。
 * 同一个 [id] 在列表中只应出现一个；[Shatter] 只负责视觉粉碎，数据移除统一由 [DeleteState] 在所有目标完成后回调。
 *
 * @param style 颗粒样式：默认 [ShatterStyle.Fine]（小件 / 卡片）；整行 / 大卡这类大块内容显式传 [ShatterStyle.Coarse]
 */
@Composable
fun DeleteTarget(
    state: DeleteState,
    id: String,
    modifier: Modifier = Modifier,
    style: ShatterStyle = ShatterStyle.Fine,
    content: @Composable () -> Unit,
) {
    // 按 id 记忆：列表没给 key、位置被别的条目复用时，不能继承上一条已经粉碎 / 收拢过的状态
    val shatter = remember(id) { ShatterState() }
    // 占位高度系数：1 = 保持原高，0 = 收拢完毕
    val collapse = remember(id) { Animatable(1f) }
    var collapsing by remember(id) { mutableStateOf(false) }
    // 尘粒是否已经全部消失（抓帧失败时立即为真，直接走收拢）
    var dustGone by remember(id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val motion = Theme.motion
    DisposableEffect(state, id) {
        state.register(id, shatter)
        onDispose { state.unregister(id, shatter) }
    }
    val startCollapse = {
        if (!collapsing) {
            collapsing = true
            scope.launch {
                collapse.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = motion.standardMs,
                        easing = motion.enterEasing,
                    ),
                )
            }
        }
    }
    LaunchedEffect(id) {
        snapshotFlow { dustGone && collapse.value == 0f }.first { it }
        state.onShattered(id)
    }
    Layout(
        modifier = modifier,
        content = {
            Shatter(
                state = shatter,
                onDustStarted = startCollapse,
                onShattered = {
                    dustGone = true
                    startCollapse()
                },
                style = style,
            ) {
                content()
            }
        },
    ) { measurables, constraints ->
        // 内容始终按原高测量、贴顶摆放：高度只在报告给父布局时收拢，
        // 尘粒不会被裁剪或重新约束，下面的条目跟着这个高度逐帧往上滑
        val placeable = measurables.first().measure(constraints)
        val height = (placeable.height * collapse.value).roundToInt()
        layout(placeable.width, height) {
            placeable.placeRelative(0, 0)
        }
    }
}

/**
 * 删除确认弹窗：由 [DeleteState] 驱动，放在页面任意位置一次即可。
 * 文案、锚点与确认按钮都来自最近一次请求；确认 / 取消后保留请求以便弹窗完整退场。
 */
@Composable
fun DeleteDialog(state: DeleteState) {
    val request = state.dialogRequest ?: return
    AlertDialog(
        visible = state.pendingConfirmation != null,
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
