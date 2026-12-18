package com.liomix.mikomi.feature.settings.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Container
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.designsystem.IconSize
import com.liomix.mikomi.core.designsystem.Theme

/**
 * 设置页卡片：统一「蓝色标题 + 内容」的外壳，前进箭头可选、默认不显示。
 *
 * - 点整卡进入下一页时传 [onClick] 并打开 [showArrow]（如「账号」）；
 * - 卡片内自带多条子入口、本身不跳转的（如「外观与交互」）保持默认无箭头，
 *   子入口用同文件的 [SettingSubCard] 排。
 *
 * @param title 卡片标题，固定用品牌蓝，与页面其他分组标题对齐
 * @param showArrow 是否在内容右侧显示前进箭头，默认关闭
 * @param onClick 整卡点击回调；为 null 时整卡不可点
 * @param contentPadding 内容区的内边距；要子卡片水波纹通到卡片边缘时可传只留底部，
 *   横向内边距改由子卡片自己给（见 [SettingSubCard]）
 * @param content 标题下方的内容
 */
@Composable
fun SettingPageCard(
    title: String,
    modifier: Modifier = Modifier,
    showArrow: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(
        start = Theme.spacing.md,
        end = Theme.spacing.md,
        bottom = Theme.spacing.md,
    ),
    content: @Composable ColumnScope.() -> Unit,
) {
    Container(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick,
        // 卡片本身不再统一加内边距：标题、内容区各自给，子卡片才能把水波纹铺到卡片边框
        contentPadding = PaddingValues(),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(
                start = Theme.spacing.md,
                end = Theme.spacing.md,
                top = Theme.spacing.md,
            ),
        )
        Spacer(Modifier.height(Theme.spacing.sm))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                content = content,
            )
            if (showArrow) {
                Spacer(Modifier.width(Theme.spacing.sm))
                MikomiIcon(
                    source = IconSource.Forward,
                    contentDescription = null,
                    size = IconSize.Medium,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 子卡片左侧的图标色块边长 */
private val SettingIconSize = 40.dp

/**
 * 设置页大卡片里的子卡片 / 子入口：左侧彩色圆角图标块 + 标题说明，整行可点。
 *
 * 不单独画卡片底，直接排在大卡片 [SettingPageCard] 的内容里；点击区占满整行宽度，
 * 水波纹由外层 [com.liomix.mikomi.core.component.Container] 裁成卡片圆角、能触到大卡片边框；
 * 横向内边距放在本地，保证图标和标题仍与大卡片标题左对齐。
 * 箭头可选、默认关闭，和参考的「分组」卡片一致，只用图标 + 文案区分入口。
 *
 * @param title 入口标题
 * @param icon 左侧图标
 * @param onClick 点击回调
 * @param subtitle 说明文字，可省
 * @param showArrow 是否在行尾显示前进箭头，默认关闭
 * @param iconContainerColor 图标色块底色
 * @param iconContentColor 图标颜色
 */
@Composable
fun SettingSubCard(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    showArrow: Boolean = false,
    iconContainerColor: Color = MaterialTheme.colorScheme.primary,
    iconContentColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Theme.spacing.md, vertical = Theme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.md),
    ) {
        Box(
            modifier = Modifier
                .size(SettingIconSize)
                .clip(MaterialTheme.shapes.medium)
                .background(iconContainerColor),
            contentAlignment = Alignment.Center,
        ) {
            MikomiIcon(
                source = icon,
                contentDescription = null,
                size = IconSize.Large,
                tint = iconContentColor,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (showArrow) {
            MikomiIcon(
                source = IconSource.Forward,
                contentDescription = null,
                size = IconSize.Medium,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
