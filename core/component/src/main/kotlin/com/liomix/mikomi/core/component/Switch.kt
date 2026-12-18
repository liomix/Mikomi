package com.liomix.mikomi.core.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.designsystem.Theme
import kotlin.math.roundToInt

/** 胶囊开关的固定尺寸。造型靠「等宽 + 平移 + 裁切」成立，改大小请改这里，别在调用点缩放。 */
object SwitchDefaults {
    val TrackWidth = 37.dp
    val TrackHeight = 20.dp
    val ThumbInset = 2.dp
    val ThumbWidth = TrackWidth - ThumbInset * 2
    val ThumbHeight = TrackHeight - ThumbInset * 2

    /** 拨片贴左 / 贴右时相对居中的位移，等于拨片宽度的一半 */
    val ThumbTravel = ThumbWidth / 2

    /** 独立开关的触控槽高度：轨道 20dp 居中，实际可点范围补到 48dp */
    val TouchTargetHeight = 48.dp
}

private val PillShape = RoundedCornerShape(percent = 50)

/** 禁用态整体淡化 */
private const val DisabledAlpha = 0.45f

/** 轨道内阴影：黑 13%、模糊半径 5dp */
private val InnerShadowColor = Color.Black.copy(alpha = 0.13f)
private val InnerShadowBlur = 5.dp

/** 开关的缓动：CSS `ease` 的同一条曲线 */
private val SwitchEasing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

/**
 * 胶囊开关：拨片不是圆点，而是一整块与轨道等宽的胶囊，被轨道裁掉一半。
 *
 * 三个位置：关贴左、按住居中（整块盖住轨道，这是唯一的按压反馈，没有水波纹）、开贴右。
 * 颜色全部取主题：轨道关 `surfaceContainerHighest`、开 `primary`；
 * 拨片日间 `surfaceContainerLowest`、夜间 `onSurface`（避免在深底上糊成一块）。
 *
 * 两种用法：
 * - **独立开关**：传 [onCheckedChange]，自己接点击并带 48dp 高的触控槽；
 * - **开关行里的指示器**：`onCheckedChange = null`，组件退化为纯视觉、不挂任何手势，
 *   点击穿透给外层整行；若想让按压时拨片也居中展开，把行的手势源经 [interactionSource] 传进来。
 *
 * @param checked 当前状态；组件不自己保存开关态
 * @param onCheckedChange 传了就自己接点击；null 表示手势由外层行负责
 * @param enabled 置灰并吞掉点击
 * @param interactionSource 外层行的交互源，按压状态由它同步到拨片
 */
@Composable
fun Switch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
) {
    // 外部给了就用外部的：开关行里手势握在行上，按压状态从行那边传过来
    val ownSource = remember { MutableInteractionSource() }
    val pressSource = interactionSource ?: ownSource
    val pressed by pressSource.collectIsPressedAsState()
    val colors = rememberSwitchColors()

    val durationMillis = Theme.motion.quickMs
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.trackOn else colors.trackOff,
        animationSpec = tween(durationMillis, easing = SwitchEasing),
        label = "switch-track-color",
    )

    // 位置而不是「开关态 + 按压态」两个动画：从任意一端到中间都是同一条插值
    val anchor = when {
        pressed -> 0.5f
        checked -> 1f
        else -> 0f
    }
    val progress by animateFloatAsState(
        targetValue = anchor,
        animationSpec = tween(durationMillis, easing = SwitchEasing),
        label = "switch-thumb-progress",
    )
    val travelPx = with(LocalDensity.current) { SwitchDefaults.ThumbTravel.toPx() }
    val thumbOffset = (progress - 0.5f) * 2f * travelPx

    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else DisabledAlpha)
            .then(
                if (onCheckedChange == null) {
                    // 纯视觉：不挂手势，点击会直接落到外层整行
                    Modifier.size(SwitchDefaults.TrackWidth, SwitchDefaults.TrackHeight)
                } else {
                    Modifier
                        .size(SwitchDefaults.TrackWidth, SwitchDefaults.TouchTargetHeight)
                        .toggleable(
                            value = checked,
                            onValueChange = onCheckedChange,
                            enabled = enabled,
                            role = Role.Switch,
                            interactionSource = pressSource,
                            indication = null,
                        )
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(SwitchDefaults.TrackWidth, SwitchDefaults.TrackHeight)
                .clip(PillShape)
                .background(trackColor)
                // 内阴影夹在轨道底色和拨片之间：盖住底色、压不到拨片
                .drawBehind { drawTrackInnerShadow() },
        ) {
            // 活动窗口：拨片超出轨道的半边被裁在这里看不见
            Box(
                modifier = Modifier
                    .padding(SwitchDefaults.ThumbInset)
                    .clip(PillShape),
            ) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(thumbOffset.roundToInt(), 0) }
                        .size(SwitchDefaults.ThumbWidth, SwitchDefaults.ThumbHeight)
                        // 投影跟着整块拨片走：被窗口裁掉的那半看不见，只在露出的一侧留下厚度
                        .shadow(
                            elevation = Theme.elevation.subtle,
                            shape = PillShape,
                            clip = false,
                        )
                        .background(colors.thumb, PillShape),
                )
            }
        }
    }
}

/**
 * 轨道内阴影：用横竖两条渐变近似 CSS `inset 0 0 10px rgba(0,0,0,.25)`。
 *
 * 不真的做离屏模糊：37×20 的胶囊上看不出差别，却省掉一整层离屏渲染。
 */
private fun DrawScope.drawTrackInnerShadow() {
    val fadeY = (InnerShadowBlur.toPx() / size.height).coerceIn(0f, 0.5f)
    val fadeX = (InnerShadowBlur.toPx() / size.width).coerceIn(0f, 0.5f)
    drawRect(
        brush = Brush.verticalGradient(
            0f to InnerShadowColor,
            fadeY to Color.Transparent,
            1f - fadeY to Color.Transparent,
            1f to InnerShadowColor,
        ),
    )
    drawRect(
        brush = Brush.horizontalGradient(
            0f to InnerShadowColor,
            fadeX to Color.Transparent,
            1f - fadeX to Color.Transparent,
            1f to InnerShadowColor,
        ),
    )
}

private class SwitchColors(
    val trackOff: Color,
    val trackOn: Color,
    val thumb: Color,
)

@Composable
private fun rememberSwitchColors(): SwitchColors {
    val scheme = MaterialTheme.colorScheme
    val dark = Theme.isDark
    return remember(scheme, dark) {
        SwitchColors(
            trackOff = scheme.surfaceContainerHighest,
            trackOn = scheme.primary,
            // 夜间 surfaceContainerLowest 太黑，会与轨道糊在一起，改用 onSurface
            thumb = if (dark) scheme.onSurface else scheme.surfaceContainerLowest,
        )
    }
}
