package com.liomix.mikomi.core.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
 * - [TagStyle.Display]：只读胶囊，`surfaceVariant` + `onSurfaceVariant`；
 * - [TagStyle.Selectable]：可点选（`Role.RadioButton`），最小触控高度取主题下限，可带前导图标。
 *
 * @param style 用途：展示或可点选；可点选时必须传 [onClick]
 * @param icon 可选前导图标
 * @param selected 是否选中（仅 [TagStyle.Selectable]）
 * @param onClick 点击回调（仅 [TagStyle.Selectable]）
 */
@Composable
fun Tag(
    text: String,
    modifier: Modifier = Modifier,
    style: TagStyle = TagStyle.Display,
    icon: ImageVector? = null,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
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
            .padding(
                horizontal = Theme.spacing.md,
                vertical = Theme.spacing.sm,
            ),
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
                    size = if (selectable) IconSize.Medium else IconSize.Small,
                    tint = contentColor,
                )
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
