package com.liomix.mikomi.core.component

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.theme.GlassKind
import com.liomix.mikomi.core.theme.GlassRole
import com.liomix.mikomi.core.theme.SimulatedGlassTint
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.core.theme.contentColor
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

    /**
     * 模拟毛玻璃底色的不透明度：0.70，约等于在黑底上留 30% 背景色透出来。
     * 参照图里那种「底色被压暗成同色系深一档」的观感：0.88 会接近纯黑，太死；
     * 0.55 又太淡、背后细节会直接穿帮，0.70 是压暗但不发死的折中。
     */
    const val ContainerAlpha = 0.70f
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

/** 记住一个 [ToastState]；宿主持有它，[Toast] 渲染它 */
@Composable
fun rememberToastState(): ToastState = remember { ToastState() }

/**
 * 全局提示状态：由宿主在根布局用 `LocalToastState provides toast` 提供唯一一份，
 * 页面只负责「说什么」（`LocalToastState.current.show("收藏成功")`），
 * 「在哪弹、让开多高」统一由宿主按当前是一级页还是有底栏决定，页面不再各自摆一个 [Toast]。
 *
 * 没有宿主时（预览等）读取到的是一个静默的默认状态，show 了也不会弹，可安全调用。
 */
val LocalToastState = staticCompositionLocalOf { ToastState() }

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
 * - **反相模拟毛玻璃**：日间黑底白字、夜间白底黑字，经 [Glass] 的模拟毛玻璃形态（不取景、
 *   不模糊，只做底色 + 提亮染色 + 顶部微光），不跟主题色相与实时模糊设置走 ——
 *   提示是临时浮层，背后内容不可控，反相实色基调 + 高不透明度才能保证任何页面都一眼读清；
 *   同时省掉每帧对背景取景模糊的开销。
 * - **不带投影**：染色与微光本身就和页面底色分开，不需要影子。投影和淡入淡出天生打架
 *   （影子画在边界外，alpha 图层的边界就是那条边界），试过两轮都是在跟它较劲，索性不要。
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

    AnimatedVisibility(
        visible = state.isVisible,
        // 提示条**不带投影**。投影画在节点边界之外，而淡入淡出要离屏图层、边界正好是节点边界 ——
        // 两者凑一起只会互相切：留在图层里被裁成直角，挂到外面又不跟着淡。
        // 它要靠「玻璃 + 模糊」和内容分开，这一层高度差交给材质，不交给影子
        modifier = modifier.then(announce),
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
    // 底色走令牌的「反相」档：日间黑底、夜间白底；配套内容色反过来
    val tint = SimulatedGlassTint.Inverse
    val foreground = tint.contentColor(MaterialTheme.colorScheme.onSurface)

    Box(modifier = Modifier.widthIn(max = ToastDefaults.MaxWidth)) {
        Glass(
            role = GlassRole.Overlay,
            kind = GlassKind.Simulated,
            shape = CircleShape,
            simulatedTint = tint,
            alpha = { ToastDefaults.ContainerAlpha },
            modifier = Modifier.matchParentSize(),
        )
        Row(
            modifier = Modifier.padding(horizontal = Theme.spacing.md, vertical = Theme.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 换 key 才能重演：退出动画还没走完时再 show 一次，旧内容还在组合里，
            // 不换 key 会接着上一轮的进度，看起来像「这次没动」
            key(round) {
                LottieIcon(
                    resId = R.raw.toast,
                    // 图标是语气，不是信息：这句话由旁边的文字说
                    contentDescription = null,
                    size = ToastDefaults.IconSize,
                    // 图标永远用素材本来的颜色，不随日 / 夜主题反相单色化
                    tint = null,
                    playback = LottiePlayback.Play(iterations = 1),
                )
            }
            Spacer(Modifier.width(Theme.spacing.sm))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = foreground,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
