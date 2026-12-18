package com.liomix.mikomi.core.component

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.designsystem.GlassRole
import com.liomix.mikomi.core.designsystem.IconSize
import com.liomix.mikomi.core.designsystem.Theme

/** 按钮的固定尺寸。按钮自己的规则留在这里，不另立令牌。 */
object ButtonDefaults {
    /** 主按钮最小高度，同时也是触控高度 */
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
 * 按钮：真毛玻璃底 + 一行居中文字（可选前导图标）。
 *
 * 底材直接交给我们自己的玻璃材质 [Glass]（`GlassRole.Overlay`）：有背景源时是**真磨砂** ——
 * 糊出背后的内容再压半透明染色、顶部微光与 1dp 发丝边；没有源或低版本退化成薄纱玻璃，
 * 不是另一套组件。文字与图标用 `primary`，禁用态在 `onSurface` 上淡化。
 *
 * 按压反馈有两层：整块缩到 90%、松手带回弹（只作用于绘制层，不参与布局）；同时
 * {clickable} 的水波纹挂在 [Glass] 的子树里，被玻璃那层 `clip(shape)` 一起裁进圆角 ——
 * 形变是手感、水波纹是此刻按在哪，少一层都会显得按钮没反应。
 *
 * 命中区仍是按钮的外接矩形：圆角只裁绘制（玻璃与波纹），不改可点范围 ——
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
    val contentColor = if (enabled) {
        scheme.primary
    } else {
        scheme.onSurface.copy(alpha = DisabledContentAlpha)
    }

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) PressedScale else 1f,
        animationSpec = if (pressed && enabled) {
            tween(durationMillis = PressInMillis, easing = PressInEasing)
        } else {
            tween(durationMillis = PressReleaseMillis, easing = PressReleaseEasing)
        },
        label = "button-press",
    )

    // 内容色即水波纹的着色源：波纹跟着主色走，禁用态也不会冒出高亮
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Glass(
            role = GlassRole.Overlay,
            shape = shape,
            modifier = modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = ButtonDefaults.Height)
                    // 点击挂在玻璃子树里：波纹处于 Glass 的 clip(shape) 之内，天然是圆角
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
                        tint = contentColor,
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
}
