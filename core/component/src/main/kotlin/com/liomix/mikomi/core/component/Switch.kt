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
import com.liomix.mikomi.core.theme.Theme
import kotlin.math.roundToInt

/** 胶囊开关的固定尺寸。造型靠「等宽 + 平移 + 裁切」成立，改大小请改这里。 */
object SwitchDefaults {
    val TrackWidth = 37.dp
    val TrackHeight = 20.dp
    val ThumbInset = 2.dp
    val ThumbWidth = TrackWidth - ThumbInset * 2
    val ThumbHeight = TrackHeight - ThumbInset * 2

    /** 拨片贴左 / 贴右时相对居中的位移，等于拨片宽度的一半 */
    val ThumbTravel = ThumbWidth / 2
}

/** 开关的使用语义：独立开关自己接点击；开关行里只作视觉，按压态由外层行提供 */
sealed interface SwitchHost {
    class Standalone(val onCheckedChange: (Boolean) -> Unit) : SwitchHost
    class InRow(val interactionSource: MutableInteractionSource) : SwitchHost
}

private val PillShape = RoundedCornerShape(percent = 50)
private const val DisabledAlpha = 0.45f
private val InnerShadowColor = Color.Black.copy(alpha = 0.13f)
private val InnerShadowBlur = 5.dp

/** 开关缓动：CSS `ease` */
private val SwitchEasing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

/**
 * 胶囊开关：拨片是一整块与轨道等宽的胶囊，被轨道裁掉一半。
 * 关贴左、按住居中、开贴右；颜色全部取主题，无水波纹。
 *
 * @param checked 当前状态；组件不保存开关态
 * @param host 使用语义：独立开关传 [SwitchHost.Standalone]；
 *   开关行里用 [SwitchHost.InRow] 传入外层行的交互源，按压时拨片同步展开
 * @param enabled 置灰并吞掉点击
 */
@Composable
fun Switch(
    checked: Boolean,
    host: SwitchHost,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val ownSource = remember { MutableInteractionSource() }
    val pressSource = when (host) {
        is SwitchHost.InRow -> host.interactionSource
        is SwitchHost.Standalone -> ownSource
    }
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
                when (host) {
                    is SwitchHost.Standalone -> Modifier
                        .size(SwitchDefaults.TrackWidth, Theme.dimension.minTouchTarget)
                        .toggleable(
                            value = checked,
                            onValueChange = host.onCheckedChange,
                            enabled = enabled,
                            role = Role.Switch,
                            interactionSource = ownSource,
                            indication = null,
                        )
                    is SwitchHost.InRow ->
                        Modifier.size(SwitchDefaults.TrackWidth, SwitchDefaults.TrackHeight)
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

/** 轨道内阴影：横竖两条渐变近似 inset 阴影，避免为 37×20 的胶囊多一层离屏 */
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
