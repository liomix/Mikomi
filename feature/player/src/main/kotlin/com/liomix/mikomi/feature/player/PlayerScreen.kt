package com.liomix.mikomi.feature.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.liomix.mikomi.core.designsystem.Theme

/**
 * 播放：最终页面本体，版面直接写在这里（不再有 `PlayerContent` 中间层）。
 *
 * 现在仍是占位。二级页没有底栏，所以留一个返回按钮避免进去出不来；
 * 接播放器时 `PlayerViewModel.player` 挂到画面上也在这个函数里。
 */
@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        TextButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                // 播放页整屏铺满（将来是视频画面），状态栏不让位；但返回键得避开它
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(Theme.spacing.xs),
        ) {
            Text("返回")
        }
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(Theme.spacing.xl),
        ) {
            Text(
                text = "播放",
                style = MaterialTheme.typography.headlineMedium,
            )
            Spacer(Modifier.height(Theme.spacing.md))
            Text(
                text = "全屏播放页：ExoPlayer 的画面铺满整屏，标题与集数浮在左下角，" +
                    "进度、倍速和清晰度切换收在控制层里。",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
