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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme

/**
 * 标签：全 App 唯一的标签入口，两种用途共用这一套外形与语义。
 *
 * - **展示标签**（不传 [onClick]）：只读的小胶囊，用于分类、属性这类不需要点的标注；
 *   底色 `surfaceVariant`、文字 `onSurfaceVariant`，内容紧凑。
 * - **选择标签**（传 [onClick]）：可点选、有选中态（单选语义 `Role.RadioButton`，外层容器用
 *   `Modifier.selectableGroup()` 归组）；未选 `surfaceContainerHigh` + `onSurfaceVariant`，
 *   选中 `primaryContainer` + `onPrimaryContainer`，最小触控高度 48dp，可带前导图标。
 *
 * 状态切换颜色用 `quickMs` 过渡，和开关、选中态同一节奏。
 *
 * @param text 标签文字（单行，超长省略）
 * @param modifier 追加在外层
 * @param icon 可选前导图标：选择标签默认 20dp，展示标签 16dp
 * @param selected 是否选中（仅选择标签生效）
 * @param onClick 点击回调；为 null 时是只读展示标签，非 null 时可选择
 */
@Composable
fun Tag(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val selectable = onClick != null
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

    Box(
        modifier = modifier
            .then(if (selectable) Modifier.heightIn(min = 48.dp) else Modifier)
            .clip(shape)
            .background(background)
            .then(
                if (onClick != null) {
                    Modifier.selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(
                horizontal = if (selectable) Theme.spacing.md else Theme.spacing.sm,
                vertical = if (selectable) Theme.spacing.sm else Theme.spacing.xs,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (selectable) Theme.spacing.sm else Theme.spacing.xs),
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
                style = if (selectable) {
                    MaterialTheme.typography.labelLarge
                } else {
                    MaterialTheme.typography.labelMedium
                },
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
