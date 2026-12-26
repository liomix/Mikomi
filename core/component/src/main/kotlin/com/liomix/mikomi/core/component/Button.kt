package com.liomix.mikomi.core.component

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import com.liomix.mikomi.core.theme.GlassKind
import com.liomix.mikomi.core.theme.GlassRole
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme

/**
 * 按钮当前只分这四种形态，不拼装额外样式：
 * 1. **纯图标 + 无背景**：`IconButton(style = IconButtonStyle.Plain)`（顶栏、页面底色上的裸图标）；
 * 2. **纯图标 + 圆形背景 + 背景主题淡色**：`IconButton()`（默认 [IconButtonStyle.Tinted]）；
 * 3. **纯图标 + 圆形背景 + 模拟毛玻璃白 / 黑**：`IconButton(style = GlassWhite / GlassBlack)`；
 * 4. **文字 + 可选前导图标 + 方形背景 + 背景主题淡色**：就是 [Button]。
 *
 * 有背景时内容色默认交给组件：淡主题色底用 `onPrimaryContainer`（同色相深一档的主题色），
 * 白 / 黑玻璃按固定底取黑 / 白；具体问题具体分析 —— 彩色素材（如 Lottie）要保留原色时
 * 由内容自己显式覆盖（如 `tint = null`），组件不强行统一着色。
 */

/** 按钮的固定尺寸。按钮自己的规则留在这里，不另立令牌。 */
object ButtonDefaults {
    /** 圆形图标按钮的默认直径（紧凑档）；需要更醒目 / 更大命中区时显式传 size */
    val Height = 40.dp

    /**
     * 方形按钮四边统一的默认内边距：文字 / 图标到背景上下左右距离完全相同。
     *
     * 方形按钮不设固定高度 —— 高度 = 内容行高 + 2 × padding，正常字号约 20dp 行高时
     * 正好约 40dp（与圆形默认直径同档），字号放大时四周仍等距。
     */
    val Padding = 10.dp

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
 * 图标按钮的全部形态：只按「有没有背景 + 背景是什么」区分，不再新增散装样式。
 * - [Plain]：纯图标 + 无背景，内容沿用所在处的 [LocalContentColor]；
 * - [Tinted]：纯图标 + 圆形主题淡底（`primaryContainer`），内容用 `onPrimaryContainer`；
 * - [GlassWhite]：纯图标 + 圆形模拟毛玻璃白底，内容固定黑；
 * - [GlassBlack]：纯图标 + 圆形模拟毛玻璃黑底，内容固定白。
 */
enum class IconButtonStyle {
    Plain,
    Tinted,
    GlassWhite,
    GlassBlack,
}

/**
 * 所有按钮共用的内容色：启用时用底色对应的内容色，禁用态在原色上淡化 ——
 * 文字按钮与圆形图标按钮用同一套规则，不再各配一套。
 */
private fun buttonContentColor(color: Color, enabled: Boolean): Color =
    if (enabled) color else color.copy(alpha = DisabledContentAlpha)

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
 * 所有按钮共用的点击区：水波纹只在「有背景」的形态传入 [indication]（由调用方按形态决定，
 * 无背景传 null 就只留按压缩放）；点击范围与背景同界 —— 修饰符链上它挂在背景与裁剪之后、
 * 内容内边距之前，所以触控范围就是那块底色本身，不多出一圈透明命中区。
 */
private fun Modifier.buttonClick(
    interaction: MutableInteractionSource,
    indication: Indication?,
    enabled: Boolean,
    onClick: () -> Unit,
): Modifier = clickable(
    interactionSource = interaction,
    indication = indication,
    enabled = enabled,
    role = Role.Button,
    onClick = onClick,
)

/** 有背景的形态才显示水波纹；无背景的纯图标按钮不传 indication，只保留按压缩放。 */
@Composable
private fun buttonIndication(hasBackground: Boolean): Indication? =
    if (hasBackground) LocalIndication.current else null

/**
 * 文字按钮（形态 4）：方形淡主题色底 + 一行居中文字（可选前导图标）。
 *
 * 底色用 `primaryContainer`（主题色的淡色）、文字与图标用 `onPrimaryContainer`（同色相深色），
 * 随色相旋钮与日 / 夜自动成立；不走实时毛玻璃，任何背景上都不会糊成一片。
 * 禁用态在原内容色上淡化。彩色图标需要保留原色时，由调用方自行处理（文字按钮图标都是单色矢量）。
 *
 * 方形底的四边留白严格相等：不设固定高度，内容（文字 + 可选前导图标）四周统一加 [padding]
 * （默认 [ButtonDefaults.Padding]，正常字号下约成 40dp 方形按钮）—— 文字 / 图标到背景
 * 上下左右的距离完全相同；字号放大时高度随内容自然撑开，四边仍保持等距。
 *
 * 按压反馈有两层：整块缩到 90%、松手带回弹（只作用于绘制层，不参与布局）；同时
 * {clickable} 的水波纹被 `clip(shape)` 一起裁进圆角 —— 形变是手感、水波纹是此刻按在哪，
 * 少一层都会显得按钮没反应。文字按钮始终有底色，所以始终带水波纹，且命中区就是这块方形底本身。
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
 * @param padding 四边统一内边距；紧凑场景（如播放页顶栏）可整体传更小一档，四边仍等距
 */
@Composable
fun Button(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    padding: Dp = ButtonDefaults.Padding,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val contentColor = buttonContentColor(scheme.onPrimaryContainer, enabled)
    val interaction = remember { MutableInteractionSource() }
    val scale by rememberButtonScale(interaction, enabled)
    val indication = buttonIndication(hasBackground = true)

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
                // 点击挂在已裁剪的背景之内：触控范围 = 底色本身，波纹天然是圆角
                .buttonClick(interaction, indication, enabled, onClick)
                // 四边同一个值：文字 / 图标到背景上下左右等距
                .padding(padding),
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
 * 圆形纯图标按钮（形态 1 – 3）：按 [style] 取唯一的底色与内容色，尺寸默认取
 * [ButtonDefaults.Height]（40dp），醒目的主操作（如 88dp 播放钮）才显式传更大值。
 *
 * - [IconButtonStyle.Plain]：无背景，内容沿用所在处的 `LocalContentColor`（顶栏裸图标）；
 * - [IconButtonStyle.Tinted]（默认）：圆形 `primaryContainer` 底 + `onPrimaryContainer` 内容；
 * - [IconButtonStyle.GlassWhite] / [GlassBlack]：圆形模拟毛玻璃固定白 / 黑底，
 *   内容默认取对比的黑 / 白；需要保留素材原色（如彩色 Lottie）由内容自己传 `tint = null`。
 *
 * 与 [Button] 共用同一套按压缩放（90% + 回弹）与点击区规则：**只有有背景的形态才显示水波纹**
 * （[Plain] 无背景，只留按压缩放）；触控范围就是背景外接范围（直径 = [size]），圆角/圆形裁剪
 * 把波纹一起收在底色内；禁用态吞掉点击并淡化内容。
 * 带开关状态的按钮（如弹幕开关）传 [toggle]：改用 `toggleable`，读屏按开关而非普通动作朗读，
 * 点击仍是同一个 [onClick]，其余样式 / 交互 / 尺寸规则完全一致。
 * 内容色已通过 [LocalContentColor] 注入，里面的 [MikomiIcon] / `LottieIcon` 不写颜色就会自动跟随。
 *
 * @param contentDescription 读屏念出来的动作名（如「收藏」「播放」）
 * @param onClick 点击回调（[toggle] 非空时即开关切换回调）
 * @param enabled 吞掉点击并淡化内容
 * @param style 形态：无背景 / 淡主题色圆底 / 白玻璃 / 黑玻璃
 * @param size 圆形直径，也是触控边长
 * @param toggle 非空表示这是开关按钮：值为当前开关状态，语义为 `Role.Switch`
 * @param content 圆内居中的图标内容
 */
@Composable
fun IconButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: IconButtonStyle = IconButtonStyle.Tinted,
    size: Dp = ButtonDefaults.Height,
    toggle: Boolean? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // 有背景时内容默认用“深一点的主题色”；白 / 黑玻璃按固定底取固定黑白 ——
    // 不随日 / 夜翻转，固定底上的对比永远成立。无背景则沿用所在处的内容色
    val baseContentColor = when (style) {
        IconButtonStyle.Plain -> LocalContentColor.current
        IconButtonStyle.Tinted -> scheme.onPrimaryContainer
        IconButtonStyle.GlassWhite -> Color.Black
        IconButtonStyle.GlassBlack -> Color.White
    }
    val contentColor = buttonContentColor(baseContentColor, enabled)
    val glassColor = when (style) {
        IconButtonStyle.GlassWhite -> Color.White
        IconButtonStyle.GlassBlack -> Color.Black
        else -> null
    }
    val interaction = remember { MutableInteractionSource() }
    val scale by rememberButtonScale(interaction, enabled)
    // 只有带背景的形态才出水波纹；Plain 无背景，只保留按压缩放
    val indication = buttonIndication(hasBackground = style != IconButtonStyle.Plain)

    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Box(
            modifier = modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .then(
                    if (style == IconButtonStyle.Tinted) {
                        Modifier.background(scheme.primaryContainer)
                    } else {
                        Modifier
                    },
                )
                // 点击与圆形底色同界：整块 size 就是背景直径，波纹沿圆裁在底色内
                .then(
                    if (toggle != null) {
                        Modifier.toggleable(
                            value = toggle,
                            interactionSource = interaction,
                            indication = indication,
                            enabled = enabled,
                            role = Role.Switch,
                            onValueChange = { onClick() },
                        )
                    } else {
                        Modifier.buttonClick(interaction, indication, enabled, onClick)
                    },
                )
                .semantics { this.contentDescription = contentDescription },
            contentAlignment = Alignment.Center,
        ) {
            if (glassColor != null) {
                // 模拟毛玻璃只负责圆底：固定白 / 黑，不取景
                Glass(
                    role = GlassRole.Overlay,
                    kind = GlassKind.Simulated,
                    shape = CircleShape,
                    color = { glassColor },
                    modifier = Modifier.matchParentSize(),
                )
            }
            content()
        }
    }
}
