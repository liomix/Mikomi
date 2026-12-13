package com.liomix.mikomi.core.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.designsystem.GlassRole
import com.liomix.mikomi.core.designsystem.Theme
import kotlinx.coroutines.delay

/** 提示条的默认档位 */
object ToastDefaults {
    /**
     * 显示时长：3 秒，正好是图标素材（[R.raw.toast]，180 帧 @60fps）演完一遍的长度。
     *
     * 不取 2 秒的理由是「演一半就撤」：素材的 78 个图层是错峰出现的，2 秒时画面还没长全，
     * 淡出会把它截在半路上。3 秒也正好在 Android 自己 `LENGTH_LONG`（3.5s）的量级上。
     */
    const val DurationMillis = 3_000L

    /**
     * 图标盒子：素材是 512 画布、可见图形占 69%，放到这里约 22dp。
     * 再小就只剩一团色块，再大就把那行字挤成两行。
     */
    val IconSize = 32.dp

    /** 最宽 320dp：一句提示不该横贯整屏，也不该被压成一条竖排的字柱 */
    val MaxWidth = 320.dp

}

/**
 * 提示的状态：谁想让提示条出现，调 [show] 就行。
 *
 * 页面不再自己写「visible 布尔 + 延时协程」那套 —— 那是提示条的固有行为，
 * 每页抄一遍迟早有一页忘了清定时器，提示条自己就留下了。
 */
@Stable
class ToastState internal constructor() {
    /** 当前这句；`null` 表示不在显示 */
    var message: String? by mutableStateOf(null)
        private set

    /** 第几轮。每次 [show] 递增，用来让图标动画重新开演 */
    var round by mutableIntStateOf(0)
        private set

    /** 最后一句：退出动画期间 [message] 已经是 null，条上的字不能跟着先空掉 */
    private var lastMessage by mutableStateOf("")

    val isVisible: Boolean get() = message != null

    /** 该显示的文字（退出过程中仍是刚消失的那句） */
    val text: String get() = message ?: lastMessage

    /** 显示一句提示。重复调会**重新计时**，而不是叠出第二条 */
    fun show(message: String) {
        lastMessage = message
        this.message = message
        round++
    }

    /** 立即收起（不等计时到）。通常只有 [Toast] 自己调 */
    fun dismiss() {
        message = null
    }
}

/** 记住一个 [ToastState]；页面持有它，[Toast] 渲染它 */
@Composable
fun rememberToastState(): ToastState = remember { ToastState() }

/**
 * 提示条：图标 + 一句话，浮在内容上方的临时反馈。
 *
 * ```kotlin
 * val toast = rememberToastState()
 * toast.show("已加入收藏")
 *
 * Toast(
 *     state = toast,
 *     modifier = Modifier
 *         .align(Alignment.BottomCenter)          // 位置由调用方给：组件不知道自己在什么容器里
 *         .windowInsetsPadding(WindowInsets.navigationBars)
 *         .padding(bottom = Theme.spacing.xl),
 * )
 * ```
 *
 * ## 三件刻意不做的事
 * - **不管位置**：贴在底边还是居中，取决于这一页有没有底栏、有没有手势条，只有页面知道。
 *   组件只管自己的形状，位置一律由 `modifier` 决定。
 * - **跟设置脱钩**：提示是一层临时浮层，用户把卡片调透之后它不该跟着一起消失，
 *   所以用 `Glass(role = GlassRole.Overlay)` —— 0.92 是常量，跟两个透明度设置无关。
 *   可读性不靠反色、靠那个下界加投影：玻璃再透也压得住背后的海报。
 * - **投影而不是描边**：投影说明它是「浮起来的、暂时的」，描边会让人读成一张卡片。
 *
 * ## 为什么形态是状态
 * 出现在屏幕上的时机、停留多久、什么时候收，都是提示条自己的事。
 * 把 [ToastState] 交给页面，页面只负责「说什么」，不负责「什么时候撤」。
 *
 * @param state 由 [rememberToastState] 创建，页面持有
 * @param durationMillis 停留时长；默认取素材一遍的长度
 */
@Composable
fun Toast(
    state: ToastState,
    modifier: Modifier = Modifier,
    durationMillis: Long = ToastDefaults.DurationMillis,
) {
    // 键是轮次：同一句话再弹一次也要重新计时，而不是接着上一轮剩下的时间
    LaunchedEffect(state.round) {
        if (!state.isVisible) return@LaunchedEffect
        delay(durationMillis)
        state.dismiss()
    }

    // 提示是「别处发生了一件事」的通知，读屏要主动念，不能等人摸到它
    val announce = Modifier.semantics { liveRegion = LiveRegionMode.Polite }

    // 投影自己淡到 0，而不是跟着节点一起被撤掉：它在入场退场图层的**外面**（放里面会被那层
    // 的边界把模糊切平，露出直角），所以得单独给它一条与淡出同步的动画 ——
    // 否则退场时内容已经透明了，影子还实打实压在那儿，收尾那一下会很硬
    val elevation by animateDpAsState(
        targetValue = if (state.isVisible) Theme.elevation.floating else Theme.elevation.none,
        animationSpec = tween(Theme.motion.quickMs),
        label = "toast-elevation",
    )

    AnimatedVisibility(
        visible = state.isVisible,
        // 投影必须挂在这一层，也就是入场/退场图层的**外面**：
        // 缩放和淡入淡出会给内容套一层自带边界的图层，投影留在里面就会被那层边界切平 ——
        // 露出直角的边，看起来像「有棱角」
        modifier = modifier
            .shadow(elevation = elevation, shape = CircleShape)
            .then(announce),
        enter = fadeIn(tween(Theme.motion.quickMs)) +
            scaleIn(tween(Theme.motion.quickMs), initialScale = 0.92f),
        exit = fadeOut(tween(Theme.motion.quickMs)) +
            scaleOut(tween(Theme.motion.quickMs), targetScale = 0.96f),
    ) {
        ToastBubble(text = state.text, round = state.round)
    }
}

@Composable
private fun ToastBubble(text: String, round: Int) {
    Box(modifier = Modifier.widthIn(max = ToastDefaults.MaxWidth)) {
        Glass(
            role = GlassRole.Overlay,
            shape = CircleShape,
            modifier = Modifier.matchParentSize(),
        )
        Row(
            modifier = Modifier.padding(horizontal = Theme.spacing.lg, vertical = Theme.spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 换 key 才能重演：退出动画还没走完时再 show 一次，旧内容还在组合里，
            // 不换 key 会接着上一轮的进度，看起来像「这次没动」
            key(round) {
                LottiePlayback(
                    resId = R.raw.toast,
                    // 图标是语气，不是信息：这句话由旁边的文字说
                    contentDescription = null,
                    size = ToastDefaults.IconSize,
                    iterations = 1,
                )
            }
            Spacer(Modifier.width(Theme.spacing.md))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
