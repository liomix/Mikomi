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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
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
import com.liomix.mikomi.core.designsystem.Theme

/**
 * 两档高度：默认 16dp（通栏滑杆，和 Pavo 的 slider 同档），色相环 24dp。
 * 差一档就够区分「调数值」和「选颜色」，不用传裸 Dp。
 */
object ProgressBarDefaults {
    val Height: Dp = 16.dp
    val TallHeight: Dp = 24.dp
}

/**
 * 进度条：一条圆角轨道 + 一个白色药丸滑块（样式照 Pavo 的主题色滑杆）。
 *
 * 三种形态由参数决定，不另开三个组件：
 *  - 只读：[onProgressChange] 为 null，没有滑块，纯展示进度
 *  - 品牌填色：不传 [brush]，进度用 `primary` 填满，轨道是 `onSurface` 的 12%
 *  - 彩虹底：传 [brush]（如色相环），整条铺开，滑块在上面游走
 *
 * 传了 [onProgressChange] 就能点能拖：点哪跳哪，横向拖动实时跟手。
 * 只认横向手势，页面纵向滚动不会被这条滑杆吃掉。
 */
@Composable
fun ProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    onProgressChange: ((Float) -> Unit)? = null,
    onProgressChangeFinished: (() -> Unit)? = null,
    brush: Brush? = null,
    height: Dp = ProgressBarDefaults.Height,
    contentDescription: String? = null,
) {
    val fraction = progress.coerceIn(0f, 1f)
    // 手势块要读「最新」回调，但 pointerInput 的 key 不能跟着 lambda 变：
    // 拖动 → 状态更新 → 重组 → 新 lambda → key 变化 → 手势重启，拖到一半就断
    val onChange = rememberUpdatedState(onProgressChange)
    val onFinished = rememberUpdatedState(onProgressChangeFinished)
    val trackShape = RoundedCornerShape(height / 4)
    val thumbWidth = height / 3
    val thumbHeight = height * 2 / 3

    BoxWithConstraints(
        modifier = modifier
            // 轨道内部全是 matchParentSize / 固定尺寸的子节点，自己不占宽就会被测成 0
            .fillMaxWidth()
            .height(height)
            .clip(trackShape)
            .progressSemantics(
                fraction = fraction,
                contentDescription = contentDescription,
                onChange = onChange,
            )
            .progressGestures(onChange = onChange, onFinished = onFinished),
    ) {
        if (brush != null) {
            Box(modifier = Modifier.matchParentSize().background(brush))
        } else {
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

        if (onProgressChange != null) {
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
        // 读屏的双指滑动、息屏手势、音量键都走到这里，等价于拖动
        setProgress { target ->
            onChange.value?.invoke(target.coerceIn(0f, 1f))
            true
        }
    }
}

/**
 * 点与拖分成两个 pointerInput，顺序不能换：点击在外层、拖动在内层。
 * 反过来「点击」会先消费掉按下事件，拖动永远收不到 start，滑杆就哑了。
 */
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
                // 松手才轮到落盘：拖动过程中每一次位移都写设置，是整个 App 被重组的源头
                onDragEnd = { onFinished.value?.invoke() },
                // 手势被系统打断/取消时同样按「结束」处理，否则草稿和预览会一直停在拖动中
                onDragCancel = { onFinished.value?.invoke() },
            )
        }
}

/**
 * 手势坐标 → 0..1。
 *
 * 点在滑杆左外侧、或拖过两端继续往外甩，坐标会跑到 `0..width` 之外 ——
 * 不夹住就会把负数（或 >1）原样交给调用方，色相 -37°、音量 -12% 都是这么来的。
 * 夹在这里而不是每个回调里各写一遍：这是**坐标换算的边界**，不是某一处手势的细节。
 */
private fun Float.fractionOf(width: Int): Float =
    if (width <= 0) 0f else (this / width).coerceIn(0f, 1f)
