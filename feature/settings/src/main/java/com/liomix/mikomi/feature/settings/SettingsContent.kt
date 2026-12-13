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
import com.liomix.mikomi.core.component.Container
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.designsystem.IconSize
import com.liomix.mikomi.core.designsystem.MikomiTheme
import com.liomix.mikomi.core.layout.BaseScreen
import com.liomix.mikomi.core.layout.shell.TopBar

/**
 * 设置页：目前只有「主题」一张卡。
 *
 * 之后每加一张卡都是同一个动作 —— 再来一个 Container，不做别的。
 * 副标题写当前值而不是「点这里」：不进二级页也能确认现在是什么状态。
 */
@Composable
fun SettingsContent(
    state: SettingsUiState,
    onBack: () -> Unit,
    onOpenTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BaseScreen(
        modifier = modifier,
        topBar = { TopBar(title = "设置", onBack = onBack) },
        contentPadding = PaddingValues(
            horizontal = MikomiTheme.spacing.lg,
            vertical = MikomiTheme.spacing.md,
        ),
    ) {
        Container(
            modifier = Modifier.fillMaxWidth(),
            onClick = onOpenTheme,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MikomiTheme.spacing.md),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "主题",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "${state.settings.themeMode.label} · 色相 ${state.settings.accentHue}°",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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
