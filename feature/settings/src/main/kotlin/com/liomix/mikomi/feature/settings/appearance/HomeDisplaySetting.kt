package com.liomix.mikomi.feature.settings.appearance

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.component.Switch
import com.liomix.mikomi.core.component.SwitchHost
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.core.layout.BaseLayout
import com.liomix.mikomi.core.layout.shell.TopBar
import com.liomix.mikomi.feature.settings.SettingsViewModel
import com.liomix.mikomi.feature.settings.shared.SettingCard

/**
 * 首页显示设置页：两张开关卡片。
 *
 * - 「上划显示顶栏控件」（默认开启）：上划到顶栏出现毛玻璃才显示头像与搜索框；
 * - 「隐藏轮播图标题」（默认开启）：轮播图上不显示番剧标题。
 *
 * 整张卡片可点（`Role.Switch`），开关本身退化为纯视觉并把按压状态交回整卡，
 * 这样点标题、说明和开关都能切换，按压时拨片也会居中展开；整卡同样不挂水波纹。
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
            SettingSwitchCard(
                title = "上划显示顶栏控件",
                description = "上划到顶栏模糊后显示头像与搜索框",
                checked = topBarControlsOnScroll,
                onCheckedChange = viewModel::setShowTopBarControlsOnScroll,
            )
            SettingSwitchCard(
                title = "隐藏轮播图标题",
                description = "轮播图上不显示番剧标题",
                checked = hideCarouselTitle,
                onCheckedChange = viewModel::setHideCarouselTitle,
            )
        }
    }
}

/** 开关卡片：整卡 `toggleable`，开关只负责视觉；点标题、说明、开关都归同一张卡 */
@Composable
private fun SettingSwitchCard(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    SettingCard(
        title = title,
        description = description,
        trailing = {
            Switch(
                checked = checked,
                host = SwitchHost.InRow(interactionSource),
            )
        },
        modifier = modifier
            .heightIn(min = 48.dp)
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Switch,
                interactionSource = interactionSource,
                // 开关类交互不用水波纹：按压反馈由拨片的展开提供
                indication = null,
            ),
    )
}
