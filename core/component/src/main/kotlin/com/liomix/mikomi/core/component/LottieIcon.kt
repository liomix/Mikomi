package com.liomix.mikomi.core.component

import androidx.annotation.RawRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.airbnb.lottie.LottieComposition
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition

/**
 * 帧状态：给一个目标帧，按动画自己的时长补间过去。
 *
 * 返回 [State] 而不是当场的 Float —— 同一个动画要在两处渲染时（内容里一处、
 * 擦除遮罩上面一处），两边读同一份状态，画面才可能一模一样。
 * 只在自己那处用，直接用 [LottieIcon] 就行。
 *
 * [resId] 是 `res/raw` 下的动画：单一资源不需要 assets 目录和字符串常量表，
 * 调用方直接给 `R.raw.xxx`，改名由编译器兜底。
 *
 * 补间时长取自 JSON 自己的 `op / fr`（36 帧 @60fps = 600ms），
 * 调用方不用写毫秒数，也就不会和资源对不上。
 */
@Composable
fun rememberLottieFrame(@RawRes resId: Int, target: Float): State<Float> {
    val composition = rememberIconComposition(resId)
    return animateFloatAsState(
        targetValue = target.coerceIn(0f, 1f),
        animationSpec = tween(
            durationMillis = composition?.duration?.toInt()?.coerceAtLeast(1) ?: 0,
            easing = LinearEasing,
        ),
        label = "lottie-frame",
    )
}

/**
 * 图标素材的 composition：同步读 Lottie 进程内缓存，缓存没有才当场解析。
 *
 * 图标素材都很小（`sun_moon` 二十几 KB），当场解析也就几毫秒；换成
 * `rememberLottieComposition` 的异步加载要等后台线程解析完再回传，
 * 进页面第一帧是空的、过一会儿图标才冒出来 —— 观感就是「渲染慢」。
 * 大体积循环动画（Loading / EmptyState）仍走 [LottiePlayback] 的异步加载，别在这里同步解析。
 */
@Composable
private fun rememberIconComposition(@RawRes resId: Int): LottieComposition? {
    val context = LocalContext.current.applicationContext
    return remember(resId) {
        LottieCompositionFactory.fromRawResSync(context, resId).value
    }
}

/**
 * 矢量动画图标：给一个目标帧，自己补间过去。日常用这个。
 *
 * 只认「0..1 的帧位置」不认业务含义 —— 什么算「开」由调用方决定，
 * 组件不知道太阳和月亮代表什么。
 *
 * [size] 直接收 Dp，**不走 `IconSize` 令牌**：令牌那几个档位是给矢量图标的线性尺寸，
 * Lottie 的可见图形由素材内部留白决定，同一个 24 在不同素材里可能只有 19。
 * 所以这里要的是「这个素材的盒子多大」，属于素材知识，只能由调用方按素材给具体值。
 */
@Composable
fun LottieIcon(
    @RawRes resId: Int,
    contentDescription: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    progress: Float = 0f,
    tint: Color? = LocalContentColor.current,
) {
    val frame = rememberLottieFrame(resId = resId, target = progress)
    LottieIconFrame(
        resId = resId,
        frame = { frame.value },
        contentDescription = contentDescription,
        modifier = modifier,
        size = size,
        tint = tint,
    )
}

/**
 * 只渲染给定帧，不做任何补间。
 *
 * 帧由 [rememberLottieFrame] 统一驱动，这里只负责画 —— 两处渲染点因此永远同帧。
 * 传 lambda 而不是 Float：读取帧状态发生在 Lottie 的绘制回调里，逐帧只失效绘制，
 * 不会让调用方每次重组都跟着重跑。
 *
 * 资源里画的是白线，所以默认按当前内容色单色化：否则浅色主题下就是白底白图。
 */
@Composable
fun LottieIconFrame(
    @RawRes resId: Int,
    frame: () -> Float,
    contentDescription: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    tint: Color? = LocalContentColor.current,
) {
    val composition = rememberIconComposition(resId)

    LottieAnimation(
        composition = composition,
        // 帧在绘制阶段才读：动画每走一帧只重画这一个图层，不带着整页/卡片一起重组
        progress = frame,
        modifier = modifier
            .size(size)
            .then(if (tint != null) Modifier.tinted(tint) else Modifier)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription },
    )
}

/**
 * 自己驱动播放：从第 0 帧走到最后，按 [iterations] 决定走几遍。
 *
 * 和 [LottieIcon] 的分工：那个认「目标帧」，用于状态切换（太阳↔月亮那种）；
 * 这个认「播放」，用于「一直在动」或「演一遍就停」。
 * 帧率与时长由素材自己的 `op / fr` 决定，调用方不写毫秒数。
 *
 * - 默认 `IterateForever`：[Loading] / [EmptyState] 这类一直在转的素材；
 * - 传 `1`：[Toast] 那种「出现时演一遍」的素材 —— 演完停在末帧，不会自己回到开头。
 *
 * [tint] 默认不染色：这几个素材本身就是彩色的（角色皮肤、衣服各有颜色），
 * 单色化会拍平成一张剪影 —— 那是 `sun_moon` 那种线稿才需要的处理。
 */
@Composable
fun LottiePlayback(
    @RawRes resId: Int,
    contentDescription: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    iterations: Int = LottieConstants.IterateForever,
    tint: Color? = null,
) {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(resId))
    val progress by animateLottieCompositionAsState(
        composition = composition,
        iterations = iterations,
    )
    LottieAnimation(
        composition = composition,
        progress = { progress },
        modifier = modifier
            .size(size)
            .then(if (tint != null) Modifier.tinted(tint) else Modifier)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription },
    )
}

/**
 * 单色化：先把动画画进独立图层，再用 SrcIn 铺一遍颜色。
 *
 * 必须离屏：直接在当前画布上 SrcIn，会把图标后面那张卡片也一起覆盖成色块。
 * 离屏后图层从全透明开始，SrcIn 只保留动画本身的透明度轮廓。
 */
private fun Modifier.tinted(color: Color): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(color = color, blendMode = BlendMode.SrcIn)
    }
