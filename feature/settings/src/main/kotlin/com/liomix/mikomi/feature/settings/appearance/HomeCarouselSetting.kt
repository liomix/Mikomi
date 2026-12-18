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
import com.liomix.mikomi.core.component.Container
import com.liomix.mikomi.core.component.Switch
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.core.layout.BaseLayout
import com.liomix.mikomi.core.layout.shell.TopBar
import com.liomix.mikomi.feature.settings.SettingsViewModel

/**
 * 轮播图设置页：目前只有一项「隐藏标题」，默认开启。
 *
 * 整行可点（`Role.Switch`），开关本身退化为纯视觉并把按压状态交回整行，
 * 这样点文字和点开关都能切换，按压时拨片也会居中展开；整行同样不挂水波纹。
 */
@Composable
fun HomeCarouselSetting(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val hideTitle = state.settings.hideCarouselTitle

    BaseLayout(
        modifier = modifier,
        topBar = { TopBar(title = "轮播图", onBack = onBack) },
        contentPadding = PaddingValues(
            horizontal = Theme.spacing.lg,
            vertical = Theme.spacing.md,
        ),
    ) {
        Container(modifier = Modifier.fillMaxWidth()) {
            val interactionSource = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = hideTitle,
                        onValueChange = viewModel::setHideCarouselTitle,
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
                        text = "隐藏标题",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "轮播图上不显示番剧标题",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = hideTitle,
                    onCheckedChange = null,
                    interactionSource = interactionSource,
                )
            }
        }
    }
}
