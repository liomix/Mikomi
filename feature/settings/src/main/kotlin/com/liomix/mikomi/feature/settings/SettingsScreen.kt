package com.liomix.mikomi.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.liomix.mikomi.core.component.Avatar
import com.liomix.mikomi.core.component.AvatarDefaults
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.core.layout.BaseLayout
import com.liomix.mikomi.core.layout.shell.TopBar
import com.liomix.mikomi.feature.settings.R
import com.liomix.mikomi.feature.settings.shared.SettingPageCard
import com.liomix.mikomi.feature.settings.shared.SettingSubCard

/**
 * 设置页：最上面是「账号」卡片，其下是「外观与交互」大卡片，
 * 大卡片内部纵列「主题」「轮播图」两个子入口（不再套子卡片）。
 *
 * 版面直接写在这里（不再有 Content 中间层）：标题与「账号」卡片的标题左对齐，
 * 每个入口是一行「彩色图标块 + 标题说明」，点整行进各自的二级设置页。
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenTheme: () -> Unit,
    onOpenHomeCarouselSetting: () -> Unit,
    onOpenAccount: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    BaseLayout(
        modifier = modifier,
        topBar = { TopBar(title = "设置", onBack = onBack) },
        contentPadding = PaddingValues(
            horizontal = Theme.spacing.lg,
            vertical = Theme.spacing.md,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.md),
        ) {
            SettingPageCard(
                title = "账号",
                showArrow = true,
                onClick = onOpenAccount,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Theme.spacing.md),
                ) {
                    Avatar(
                        painter = painterResource(R.drawable.profile_avatar),
                        size = AvatarDefaults.Size,
                        contentDescription = null,
                    )
                    Text(
                        text = "Liomix",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            SettingPageCard(
                title = "外观与交互",
                // 未点击整卡：内容区不留内边距，上下左右留白由子卡片可点击区域自己给，
                // 水波纹才能一直铺到卡片左右与底部边框
                contentPadding = PaddingValues(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Theme.spacing.xs),
                ) {
                    SettingSubCard(
                        title = "主题",
                        icon = IconSource.Palette,
                        onClick = onOpenTheme,
                        subtitle = "配色、明暗与玻璃材质",
                    )
                    SettingSubCard(
                        title = "轮播图",
                        icon = IconSource.Carousel,
                        onClick = onOpenHomeCarouselSetting,
                        subtitle = "隐藏标题等显示选项",
                        iconContainerColor = MaterialTheme.colorScheme.tertiary,
                        iconContentColor = MaterialTheme.colorScheme.onTertiary,
                    )
                }
            }
        }
    }
}
