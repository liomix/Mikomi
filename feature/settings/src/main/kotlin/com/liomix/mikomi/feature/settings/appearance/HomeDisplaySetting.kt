package com.liomix.mikomi.feature.settings.appearance

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.component.Switch
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.core.layout.BaseLayout
import com.liomix.mikomi.core.layout.shell.TopBar
import com.liomix.mikomi.feature.settings.SettingsViewModel
import com.liomix.mikomi.feature.settings.shared.SettingPageCard

/**
 * 首页显示设置页：分「顶栏」「轮播图」两组开关。
 *
 * - 顶栏 →「上划显示顶栏控件」（默认开启）：上划到顶栏出现毛玻璃时才显示头像与搜索框；
 * - 轮播图 →「隐藏标题」（默认开启）：轮播图上不显示番剧标题。
 *
 * 整行可点（`Role.Switch`），开关本身退化为纯视觉并把按压状态交回整行，
 * 这样点文字和点开关都能切换，按压时拨片也会居中展开；整行同样不挂水波纹。
 */
@Composable
fun HomeDisplaySetting(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val topBarControlsOnScroll = state.settings.showTopBarControlsOnScroll
    val hideCarouselTitle = state.settings.hideCarouselTitle

    BaseLayout(
        modifier = modifier,
        topBar = { TopBar(title = "首页显示", onBack = onBack) },
        contentPadding = PaddingValues(
            horizontal = Theme.spacing.lg,
            vertical = Theme.spacing.md,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.md),
        ) {
            SettingPageCard(title = "顶栏") {
                SettingSwitchRow(
                    title = "上划显示顶栏控件",
                    summary = "上划到顶栏变模糊时才显示头像和搜索框",
                    checked = topBarControlsOnScroll,
                    onCheckedChange = viewModel::setShowTopBarControlsOnScroll,
                )
            }
            SettingPageCard(title = "轮播图") {
                SettingSwitchRow(
                    title = "隐藏标题",
                    summary = "轮播图上不显示番剧标题",
                    checked = hideCarouselTitle,
                    onCheckedChange = viewModel::setHideCarouselTitle,
                )
            }
        }
    }
}

/** 设置开关行：整行 `toggleable`，开关只负责视觉；点文字、点开关都归同一行 */
@Composable
private fun SettingSwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Switch,
                interactionSource = interactionSource,
                // 开关类交互不用水波纹：按压反馈由拨片的展开提供
                indication = null,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.md),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            interactionSource = interactionSource,
        )
    }
}
