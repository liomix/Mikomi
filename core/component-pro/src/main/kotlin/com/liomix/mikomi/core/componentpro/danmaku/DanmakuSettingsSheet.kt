package com.liomix.mikomi.core.componentpro.danmaku

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.liomix.mikomi.core.component.SideSheet
import com.liomix.mikomi.core.model.DanmakuSettings
import com.liomix.mikomi.core.theme.Theme

/**
 * 弹幕设置抽屉：播放器全屏「弹幕设置」的承载壳，[SideSheet] 包 [DanmakuSettingsPanel]。
 *
 * 抽屉给面板提供标题与滚动容器；面板自身不滚动，放进抽屉恰好在标题下铺满剩余高度。
 *
 * @param visible 是否显示
 * @param settings 当前弹幕设置
 * @param onSettingsChange 设置变更回调（完整设置对象）
 * @param onDismissRequest 关闭抽屉
 */
@Composable
fun DanmakuSettingsSheet(
    visible: Boolean,
    settings: DanmakuSettings,
    onSettingsChange: (DanmakuSettings) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SideSheet(
        visible = visible,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
    ) {
        Text(
            text = "弹幕设置",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(Theme.spacing.sm))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = Theme.spacing.lg),
        ) {
            DanmakuSettingsPanel(
                settings = settings,
                onSettingsChange = onSettingsChange,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
