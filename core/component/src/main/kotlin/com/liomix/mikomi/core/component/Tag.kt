package com.liomix.mikomi.core.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.theme.GlassKind
import com.liomix.mikomi.core.theme.GlassRole
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme

/**
 * 标签的三种形态：
 * - [Display]：只读展示；
 * - [Selectable]：可点选；
 * - [Glass]：压在视频 / 图片上的模拟毛玻璃只读标签（固定深色玻璃底 + 白色内容）。
 */
enum class TagStyle {
    Display,
    Selectable,
    Glass,
}

/** 玻璃标签的底色：压在不透控的画面（视频 / 封面）上，固定黑玻璃，不随日 / 夜翻转 */
private val GlassTagColor: () -> Color = { Color.Black }

/**
 * 标签：全 App 唯一的标签入口，外形与语义由 [style] 显式选择。
 * - [TagStyle.Display]：只读胶囊，`surfaceVariant` + `onSurfaceVariant`；可只给图标（如弹幕胶囊）；
 * - [TagStyle.Selectable]：可点选（`Role.RadioButton`），最小触控高度取主题下限，可带前导图标；
 * - [TagStyle.Glass]：只读、圆形模拟毛玻璃胶囊，复用 [Glass] 的浮层档（恒定透明度，不跟设置）：
 *   底色固定黑、内容固定白，不随日 / 夜主题翻转 —— 它压在视频 / 图片上，对比度不能看主题脸色；
 *   行为同样由调用方通过 modifier 显式附加（如无波纹点击），默认按最小触控尺寸（24 图标 + 四边 md）。
 *
 * 外形按内容自动区分：**纯图标直接做成正圆**（内边距缺省时四边等宽）；图标 + 文字 / 纯文字用圆角方形。
 *
 * 需要在胶囊内给某一段文字单独上色时，用接收 [AnnotatedString] 的重载。
 *
 * @param text 标签文字；只放图标时可不传（此时 [icon] 必传）
 * @param style 形态：展示 / 可点选 / 模拟毛玻璃；可点选时必须传 [onClick]
 * @param icon 可选前导图标
 * @param iconSize 图标档位；不传按形态取默认（展示 Small / 可点选 Medium / 毛玻璃 Large）
 * @param iconModifier 图标的额外修饰（如旋转动画）：只作用于图标本身，不带着胶囊一起转
 * @param contentPadding 胶囊内边距；不传用默认（展示与可点选为横向 md / 纵向 sm，毛玻璃为四边 md）
 * @param shape 外形覆写；不传按形态取默认（展示小圆角 / 可点选 medium / 毛玻璃圆形）。
 *   纯图标开关等需要圆形胶囊时显式传 `CircleShape`，内边距也配成四边等宽才是正圆
 * @param selected 是否选中（仅 [TagStyle.Selectable]）
 * @param onClick 点击回调（仅 [TagStyle.Selectable]）
 */
@Composable
fun Tag(
    text: String? = null,
    modifier: Modifier = Modifier,
    style: TagStyle = TagStyle.Display,
    icon: ImageVector? = null,
    iconSize: IconSize? = null,
    iconModifier: Modifier = Modifier,
    contentPadding: PaddingValues? = null,
    shape: Shape? = null,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    TagContent(
        label = text?.takeIf { it.isNotEmpty() }?.let { buildAnnotatedString { append(it) } },
        modifier = modifier,
        style = style,
        icon = icon,
        iconSize = iconSize,
        iconModifier = iconModifier,
        contentPadding = contentPadding,
        shape = shape,
        selected = selected,
        onClick = onClick,
    )
}

/** [Tag] 的富文本重载：胶囊内文字可带局部样式（如集数数字用主题色）。 */
@Composable
fun Tag(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    style: TagStyle = TagStyle.Display,
    icon: ImageVector? = null,
    iconSize: IconSize? = null,
    iconModifier: Modifier = Modifier,
    contentPadding: PaddingValues? = null,
    shape: Shape? = null,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    TagContent(
        label = text.takeIf { it.text.isNotEmpty() },
        modifier = modifier,
        style = style,
        icon = icon,
        iconSize = iconSize,
        iconModifier = iconModifier,
        contentPadding = contentPadding,
        shape = shape,
        selected = selected,
        onClick = onClick,
    )
}

@Composable
private fun TagContent(
    label: AnnotatedString?,
    modifier: Modifier,
    style: TagStyle,
    icon: ImageVector?,
    iconSize: IconSize?,
    iconModifier: Modifier,
    contentPadding: PaddingValues?,
    shape: Shape?,
    selected: Boolean,
    onClick: (() -> Unit)?,
) {
    require(label != null || icon != null) { "Tag 至少要有文字或图标" }
    val selectable = style == TagStyle.Selectable
    val glass = style == TagStyle.Glass
    if (selectable) {
        requireNotNull(onClick) { "TagStyle.Selectable 必须传 onClick" }
    } else {
        require(!selected && onClick == null) { "展示标签不接收 selected / onClick" }
    }

    val pureIcon = label == null
    val resolvedIconSize = iconSize ?: when (style) {
        TagStyle.Selectable -> IconSize.Medium
        TagStyle.Display -> IconSize.Small
        TagStyle.Glass -> IconSize.Large
    }
    val scheme = MaterialTheme.colorScheme
    // 纯图标一律正圆；带文字才按形态用圆角方形（毛玻璃固定圆形）
    val resolvedShape = shape ?: when {
        glass -> CircleShape
        pureIcon -> CircleShape
        selectable -> MaterialTheme.shapes.medium
        else -> MaterialTheme.shapes.small
    }
    val background by animateColorAsState(
        targetValue = when {
            glass -> Color.Transparent
            !selectable -> scheme.surfaceVariant
            selected -> scheme.primaryContainer
            else -> scheme.surfaceContainerHigh
        },
        animationSpec = tween(Theme.motion.quickMs),
        label = "tag-background",
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            glass -> Color.White
            selectable && selected -> scheme.onPrimaryContainer
            else -> scheme.onSurfaceVariant
        },
        animationSpec = tween(Theme.motion.quickMs),
        label = "tag-content",
    )
    val padding = contentPadding ?: when {
        glass -> PaddingValues(Theme.spacing.md)
        // 纯图标要正圆：四边等宽；可点选的要撑到最小触控尺寸（正圆）
        // 纯图标要正圆 / 正方：四边等宽。可点选的撑到最小触控尺寸；
        // 展示标签与带文字的展示标签等高 —— 文字标签高 = labelLarge 行高 + 上下 sm，
        // 图标标签用同一总高反算四边内边距（随字体缩放同步），两者天然对齐，不等调用方补尺寸
        pureIcon -> {
            val side = if (selectable) {
                ((Theme.dimension.minTouchTarget - resolvedIconSize.dp) / 2)
                    .coerceAtLeast(Theme.spacing.xs)
            } else {
                val labelHeight = with(LocalDensity.current) {
                    MaterialTheme.typography.labelLarge.lineHeight.toDp()
                }
                Theme.spacing.sm + ((labelHeight - resolvedIconSize.dp) / 2).coerceAtLeast(0.dp)
            }
            PaddingValues(side)
        }
        else -> PaddingValues(
            horizontal = Theme.spacing.md,
            vertical = Theme.spacing.sm,
        )
    }
    val click = onClick ?: {}

    Box(
        modifier = modifier
            .then(
                if (selectable || glass) Modifier.heightIn(min = Theme.dimension.minTouchTarget) else Modifier,
            )
            .then(
                if (glass) {
                    Modifier
                } else {
                    Modifier
                        .clip(resolvedShape)
                        .background(background)
                },
            )
            .then(
                if (selectable) {
                    Modifier.selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = click,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (glass) {
            // 唯一玻璃入口画的模拟毛玻璃：浮层档恒定透明度，底色与内容在 Tag 层固定
            Glass(
                role = GlassRole.Overlay,
                kind = GlassKind.Simulated,
                shape = resolvedShape,
                color = GlassTagColor,
                modifier = Modifier.matchParentSize(),
            )
        }
        Row(
            modifier = Modifier.padding(padding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(
                if (selectable) Theme.spacing.sm else Theme.spacing.xs,
            ),
        ) {
            if (icon != null) {
                MikomiIcon(
                    source = icon,
                    contentDescription = null,
                    modifier = iconModifier,
                    size = resolvedIconSize,
                    tint = contentColor,
                )
            }
            if (label != null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
