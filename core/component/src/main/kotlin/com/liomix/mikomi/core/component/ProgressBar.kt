package com.liomix.mikomi.core.component

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.theme.Hue
import com.liomix.mikomi.core.theme.Theme

/** 三档高度：默认 16dp，色相环 24dp，浮层细条 4dp */
object ProgressBarDefaults {
    val Height: Dp = 16.dp
    val TallHeight: Dp = 24.dp
    val ThinHeight: Dp = 4.dp
}

/** 轨道样式：品牌色填充、色相光谱底，或压媒体 / 浮层上的半透明细条 */
sealed interface ProgressBarStyle {
    /** 品牌色填充 */
    data object Brand : ProgressBarStyle

    /** 色相光谱底 */
    data object Spectrum : ProgressBarStyle

    /** 压媒体 / 浮层上：半透明白轨 + 主题色填充，两端圆头 */
    data object Overlay : ProgressBarStyle
}

/** 交互语义：只读展示，或可点可拖的滑杆 */
sealed interface ProgressBarInteraction {
    data object ReadOnly : ProgressBarInteraction
    class Slider(
        val onProgressChange: (Float) -> Unit,
        val onProgressChangeFinished: () -> Unit = {},
    ) : ProgressBarInteraction
}

/**
 * 进度条：圆角轨道 + 白色药丸滑块，样式与交互语义都由调用方显式选择。
 * 只认横向手势，页面纵向滚动不受影响。
 *
 * @param progress 进度 0..1，越界会被夹住
 * @param interaction 只读或可拖动；可拖动时点击跳转、横向拖动跟手
 * @param style 轨道样式：品牌色或色相光谱
 * @param height 轨道高度，默认取 [ProgressBarDefaults.Height]
 * @param width 轨道宽度；不传铺满可用宽，传了固定
 */
@Composable
fun ProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    interaction: ProgressBarInteraction = ProgressBarInteraction.ReadOnly,
    style: ProgressBarStyle = ProgressBarStyle.Brand,
    height: Dp = ProgressBarDefaults.Height,
    width: Dp = Dp.Unspecified,
    contentDescription: String? = null,
) {
    val fraction = progress.coerceIn(0f, 1f)
    val slider = interaction as? ProgressBarInteraction.Slider
    // 手势块要读最新回调，但 pointerInput 的 key 不能随 lambda 变化
    val onChange = rememberUpdatedState(slider?.onProgressChange)
    val onFinished = rememberUpdatedState(slider?.onProgressChangeFinished)
    val trackShape = when (style) {
        ProgressBarStyle.Overlay -> RoundedCornerShape(height / 2)
        else -> RoundedCornerShape(height / 4)
    }
    val thumbWidth = height / 3
    val thumbHeight = height * 2 / 3
    val spectrum = remember { Brush.horizontalGradient(Hue.spectrum()) }

    BoxWithConstraints(
        modifier = modifier
            .then(if (width == Dp.Unspecified) Modifier.fillMaxWidth() else Modifier.width(width))
            .height(height)
            .clip(trackShape)
            .progressSemantics(
                fraction = fraction,
                contentDescription = contentDescription,
                onChange = onChange,
            )
            .progressGestures(onChange = onChange, onFinished = onFinished),
    ) {
        when (style) {
            ProgressBarStyle.Spectrum -> {
                Box(modifier = Modifier.matchParentSize().background(spectrum))
            }
            ProgressBarStyle.Brand -> {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .fillMaxWidth(fraction)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
            ProgressBarStyle.Overlay -> {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color.White.copy(alpha = 0.30f)),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .fillMaxWidth(fraction)
                        .clip(trackShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }

        if (slider != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = (maxWidth - thumbWidth) * fraction)
                    .size(width = thumbWidth, height = thumbHeight)
                    .shadow(elevation = Theme.elevation.subtle, shape = RoundedCornerShape(2.dp))
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.82f)),
            )
        }
    }
}

private fun Modifier.progressSemantics(
    fraction: Float,
    contentDescription: String?,
    onChange: State<((Float) -> Unit)?>,
): Modifier = semantics {
    if (contentDescription != null) this.contentDescription = contentDescription
    progressBarRangeInfo = ProgressBarRangeInfo(current = fraction, range = 0f..1f)
    if (onChange.value != null) {
        setProgress { target ->
            onChange.value?.invoke(target.coerceIn(0f, 1f))
            true
        }
    }
}

/** 点与拖分成两个 pointerInput：点击在外层、拖动在内层，否则点击会先吃掉按下事件 */
private fun Modifier.progressGestures(
    onChange: State<((Float) -> Unit)?>,
    onFinished: State<(() -> Unit)?>,
): Modifier {
    if (onChange.value == null) return this
    return this
        .pointerInput(Unit) {
            detectTapGestures { offset ->
                onChange.value?.invoke(offset.x.fractionOf(size.width))
                onFinished.value?.invoke()
            }
        }
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = { offset -> onChange.value?.invoke(offset.x.fractionOf(size.width)) },
                onHorizontalDrag = { change, _ ->
                    onChange.value?.invoke(change.position.x.fractionOf(size.width))
                },
                onDragEnd = { onFinished.value?.invoke() },
                onDragCancel = { onFinished.value?.invoke() },
            )
        }
}

/** 手势坐标 → 0..1，夹在边界内 */
private fun Float.fractionOf(width: Int): Float =
    if (width <= 0) 0f else (this / width).coerceIn(0f, 1f)
