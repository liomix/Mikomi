package com.liomix.mikomi.feature.settings.playback

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.componentpro.danmaku.DanmakuSettingsPanel
import com.liomix.mikomi.core.layout.BaseLayout
import com.liomix.mikomi.core.layout.shell.TopBar
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.feature.settings.SettingsViewModel

/**
 * 弹幕设置二级页：与播放器全屏侧栏共用同一份受控 [DanmakuSettingsPanel]，
 * 只换承载壳（页面骨架 + 顶栏），设置读写仍走设置页的 [SettingsViewModel]。
 */
@Composable
fun DanmakuSetting(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    BaseLayout(
        modifier = modifier,
        topBar = { TopBar(title = "弹幕设置", onBack = onBack) },
        contentPadding = PaddingValues(
            horizontal = Theme.spacing.lg,
            vertical = Theme.spacing.md,
        ),
    ) {
        DanmakuSettingsPanel(
            settings = state.settings.danmaku,
            onSettingsChange = viewModel::setDanmaku,
        )
    }
}
