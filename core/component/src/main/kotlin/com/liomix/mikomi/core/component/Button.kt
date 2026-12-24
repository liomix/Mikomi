package com.liomix.mikomi.core.component

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme

/** 按钮的固定尺寸。按钮自己的规则留在这里，不另立令牌。 */
object ButtonDefaults {
    /** 主按钮最小高度，同时也是触控高度；圆形图标按钮的默认直径也取这一档 */
    val Height = 48.dp

    /** 前导图标：与 14sp 文字同排时 20 刚好略高于字身，不抢文字的主位 */
    val LeadingIconSize = IconSize.Medium
}

/** 禁用态的内容淡化 */
private const val DisabledContentAlpha = 0.38f

/** 按下缩到 90%，松手 350ms 带过冲弹回 */
private const val PressedScale = 0.90f
private const val PressInMillis = 80
private const val PressReleaseMillis = 350

private val PressInEasing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

/** 松手回弹：Android `OvershootInterpolator(1.5)` 的单峰曲线，冲过 100% 一次就收住 */
private val PressReleaseEasing = object : Easing {
    override fun transform(fraction: Float): Float {
        val t = fraction - 1f
        val amount = 1.5f
        return t * t * ((amount + 1f) * t + amount) + 1f
    }
}

/**
 * 所有按钮共用的内容色：主题色淡底（`primaryContainer`）上的深色内容（`onPrimaryContainer`），
 * 禁用态在原色上淡化 —— 文字按钮与圆形图标按钮用同一对令牌，不再各配一套。
 */
private fun buttonContentColor(scheme: ColorScheme, enabled: Boolean): Color =
    if (enabled) {
        scheme.onPrimaryContainer
    } else {
        scheme.onPrimaryContainer.copy(alpha = DisabledContentAlpha)
    }

/**
 * 所有按钮共用的按压缩放：按下 90%、松手带回弹（只作用在绘制层，不参与布局）。
 * 监听同一个 [interaction] 源，水波纹与缩放因此始终同拍。
 */
@Composable
private fun rememberButtonScale(
    interaction: MutableInteractionSource,
    enabled: Boolean,
): State<Float> {
    val pressed by interaction.collectIsPressedAsState()
    return animateFloatAsState(
        targetValue = if (pressed && enabled) PressedScale else 1f,
        animationSpec = if (pressed && enabled) {
            tween(durationMillis = PressInMillis, easing = PressInEasing)
        } else {
            tween(durationMillis = PressReleaseMillis, easing = PressReleaseEasing)
        },
        label = "button-press",
    )
}

/**
 * 按钮：主题色淡底 + 一行居中文字（可选前导图标）。
 *
 * 底色用 `primaryContainer`（主题色的淡色）、文字与图标用 `onPrimaryContainer`（同色相深色），
 * 随色相旋钮与日 / 夜自动成立；不走实时毛玻璃，任何背景上都不会糊成一片。
 * 禁用态在原内容色上淡化。
 *
 * 按压反馈有两层：整块缩到 90%、松手带回弹（只作用于绘制层，不参与布局）；同时
 * {clickable} 的水波纹被 `clip(shape)` 一起裁进圆角 —— 形变是手感、水波纹是此刻按在哪，
 * 少一层都会显得按钮没反应。
 *
 * 命中区仍是按钮的外接矩形：圆角只裁绘制（底色与波纹），不改可点范围 ——
 * 平台、读屏、键盘焦点都按矩形算命中；相邻按钮需要防抢点击靠布局间距，而不是裁命中区。
 *
 * 前导图标只作装饰，对无障碍隐藏（`contentDescription = null`），语义由文字承担。
 *
 * @param text 按钮文案
 * @param onClick 点击回调
 * @param enabled 吞掉点击并淡化内容
 * @param leadingIcon 前导图标（如返回箭头），可省
 */
@Composable
fun Button(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val contentColor = buttonContentColor(scheme, enabled)
    val interaction = remember { MutableInteractionSource() }
    val scale by rememberButtonScale(interaction, enabled)

    // 内容色即水波纹的着色源：波纹跟着主题色深色走，禁用态也不会冒出高亮
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Row(
            modifier = modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(shape)
                .background(scheme.primaryContainer)
                .heightIn(min = ButtonDefaults.Height)
                // 点击挂在已裁剪的背景之内：波纹天然是圆角
                .clickable(
                    interactionSource = interaction,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = Theme.spacing.xl),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (leadingIcon != null) {
                MikomiIcon(
                    source = leadingIcon,
                    contentDescription = null,
                    size = ButtonDefaults.LeadingIconSize,
                )
                Spacer(Modifier.width(Theme.spacing.sm))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 圆形纯图标按钮：[Button] 的图标形态，与文字按钮共用同一套底色 / 内容色、按压缩放与
 * 水波纹规则；区别只在形状（正圆）与没有文案 —— 描述由 [contentDescription] 给读屏。
 *
 * 尺寸默认取 [ButtonDefaults.Height]（48dp 触控下限），悬浮栏这类更醒目的场景可传更大值。
 * 内部内容色已通过 `LocalContentColor` 注入为 `onPrimaryContainer`，
 * 里面的 [MikomiIcon] / `LottieIcon` 不写颜色就会自动跟随。
 *
 * @param contentDescription 读屏念出来的动作名（如「收藏」「播放」）
 * @param onClick 点击回调
 * @param enabled 吞掉点击并淡化内容
 * @param size 圆形直径，也是触控边长
 * @param content 圆内居中的图标内容
 */
@Composable
fun IconButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = ButtonDefaults.Height,
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val contentColor = buttonContentColor(scheme, enabled)
    val interaction = remember { MutableInteractionSource() }
    val scale by rememberButtonScale(interaction, enabled)

    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Box(
            modifier = modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .background(scheme.primaryContainer)
                .clickable(
                    interactionSource = interaction,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .semantics { this.contentDescription = contentDescription },
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}
