package com.liomix.mikomi.core.component

import androidx.annotation.RawRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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

/** 动画图标的播放语义 */
sealed interface LottiePlayback {
    /** 补间到目标帧（0..1） */
    class Target(val progress: Float) : LottiePlayback

    /** 外部帧驱动：同一动画多处绘制时共享一份帧状态 */
    class Driven(val frame: () -> Float) : LottiePlayback

    /** 播放动画：迭代次数默认一直循环，传 1 演一遍停在末帧 */
    class Play(val iterations: Int = LottieConstants.IterateForever) : LottiePlayback

    /**
     * 倒放动画：从末帧（1f）逆着演回首帧（0f）并停住。
     * 用于「撤销」类反馈（如取消收藏：把收藏那一下原路倒回去）。
     * 每次进入组合（或换 key）演一遍；迭代次数默认 1；演完回调 [onFinished] 便于调用方收尾。
     */
    class Reverse(
        val iterations: Int = 1,
        val onFinished: (() -> Unit)? = null,
    ) : LottiePlayback
}

/**
 * 帧状态：给目标帧，按动画自身时长补间过去。
 * 同一动画多处绘制（如主题图标 + 擦除遮罩图标）时共享这一份状态。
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
 * 动画图标：全 App 唯一入口，播放语义由 [playback] 显式选择。
 *
 * [size] 直接收 Dp：Lottie 的可见图形由素材留白决定，不套矢量图标档位。
 * [tint] 默认跟当前内容色；彩色素材传 `null` 保留原色。
 */
@Composable
fun LottieIcon(
    @RawRes resId: Int,
    contentDescription: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    tint: Color? = LocalContentColor.current,
    playback: LottiePlayback = LottiePlayback.Target(0f),
) {
    when (playback) {
        is LottiePlayback.Target -> {
            val frame = rememberLottieFrame(resId = resId, target = playback.progress)
            LottieFrame(
                resId = resId,
                frame = { frame.value },
                contentDescription = contentDescription,
                size = size,
                modifier = modifier,
                tint = tint,
            )
        }
        is LottiePlayback.Driven -> LottieFrame(
            resId = resId,
            frame = playback.frame,
            contentDescription = contentDescription,
            size = size,
            modifier = modifier,
            tint = tint,
        )
        is LottiePlayback.Play -> {
            val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(resId))
            val progress by animateLottieCompositionAsState(
                composition = composition,
                iterations = playback.iterations,
            )
            LottieAnimation(
                composition = composition,
                progress = { progress },
                modifier = modifier.lottie(size, tint, contentDescription),
            )
        }
        is LottiePlayback.Reverse -> {
            val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(resId))
            val progress = remember { Animatable(1f) }
            val durationMs = (composition?.duration ?: 0L).toInt().coerceAtLeast(1)
            val finished by rememberUpdatedState(playback.onFinished)
            // 进组合（或调用方换 key）演一遍：末帧 → 首帧，线性按素材自身时长走完
            LaunchedEffect(composition, playback.iterations) {
                if (composition == null) return@LaunchedEffect
                repeat(playback.iterations.coerceAtLeast(1)) {
                    progress.snapTo(1f)
                    progress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = durationMs, easing = LinearEasing),
                    )
                }
                finished?.invoke()
            }
            LottieAnimation(
                composition = composition,
                progress = { progress.value },
                modifier = modifier.lottie(size, tint, contentDescription),
            )
        }
    }
}

/** 小图标同步读进程内缓存，避免首帧空白；大循环动画仍走异步加载 */
@Composable
private fun rememberIconComposition(@RawRes resId: Int): LottieComposition? {
    val context = LocalContext.current.applicationContext
    return remember(resId) {
        LottieCompositionFactory.fromRawResSync(context, resId).value
    }
}

@Composable
private fun LottieFrame(
    @RawRes resId: Int,
    frame: () -> Float,
    contentDescription: String?,
    size: Dp,
    modifier: Modifier,
    tint: Color?,
) {
    val composition = rememberIconComposition(resId)
    LottieAnimation(
        composition = composition,
        progress = frame,
        modifier = modifier.lottie(size, tint, contentDescription),
    )
}

private fun Modifier.lottie(boxSize: Dp, tint: Color?, contentDescription: String?): Modifier =
    size(boxSize)
        .then(if (tint != null) Modifier.tinted(tint) else Modifier)
        .semantics { if (contentDescription != null) this.contentDescription = contentDescription }

/** 单色化：离屏后用 SrcIn 铺色，避免覆盖图标背后的内容 */
private fun Modifier.tinted(color: Color): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(color = color, blendMode = BlendMode.SrcIn)
    }
