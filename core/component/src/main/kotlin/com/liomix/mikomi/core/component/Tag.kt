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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme

/** 标签的两种用途：只读展示，或可点选 */
enum class TagStyle {
    Display,
    Selectable,
}

/**
 * 标签：全 App 唯一的标签入口，外形与语义由 [style] 显式选择。
 * - [TagStyle.Display]：只读胶囊，`surfaceVariant` + `onSurfaceVariant`；可只给图标（如弹幕胶囊）；
 * - [TagStyle.Selectable]：可点选（`Role.RadioButton`），最小触控高度取主题下限，可带前导图标。
 *
 * 需要在胶囊内给某一段文字单独上色时，用接收 [AnnotatedString] 的重载。
 *
 * @param text 标签文字；只放图标时可不传（此时 [icon] 必传）
 * @param style 用途：展示或可点选；可点选时必须传 [onClick]
 * @param icon 可选前导图标
 * @param iconSize 图标档位；不传按语义取默认（展示 Small / 可点选 Medium），纯图标胶囊可显式放大
 * @param iconModifier 图标的额外修饰（如旋转动画）：只作用于图标本身，不带着胶囊一起转
 * @param contentPadding 胶囊内边距；不传用默认（横向 md / 纵向 sm），紧凑图标胶囊可显式收窄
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
    selected: Boolean,
    onClick: (() -> Unit)?,
) {
    require(label != null || icon != null) { "Tag 至少要有文字或图标" }
    val selectable = style == TagStyle.Selectable
    if (selectable) {
        requireNotNull(onClick) { "TagStyle.Selectable 必须传 onClick" }
    } else {
        require(!selected && onClick == null) { "展示标签不接收 selected / onClick" }
    }

    val scheme = MaterialTheme.colorScheme
    val shape = if (selectable) MaterialTheme.shapes.medium else MaterialTheme.shapes.small
    val background by animateColorAsState(
        targetValue = when {
            !selectable -> scheme.surfaceVariant
            selected -> scheme.primaryContainer
            else -> scheme.surfaceContainerHigh
        },
        animationSpec = tween(Theme.motion.quickMs),
        label = "tag-background",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selectable && selected) {
            scheme.onPrimaryContainer
        } else {
            scheme.onSurfaceVariant
        },
        animationSpec = tween(Theme.motion.quickMs),
        label = "tag-content",
    )
    val padding = contentPadding ?: PaddingValues(
        horizontal = Theme.spacing.md,
        vertical = Theme.spacing.sm,
    )
    val click = onClick ?: {}

    Box(
        modifier = modifier
            .then(
                if (selectable) Modifier.heightIn(min = Theme.dimension.minTouchTarget) else Modifier,
            )
            .clip(shape)
            .background(background)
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
            )
            .padding(padding),
        contentAlignment = Alignment.Center,
    ) {
        Row(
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
                    size = iconSize ?: if (selectable) IconSize.Medium else IconSize.Small,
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
