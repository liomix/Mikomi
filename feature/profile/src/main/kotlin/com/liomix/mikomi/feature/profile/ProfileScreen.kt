package com.liomix.mikomi.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.designsystem.IconSize
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.core.layout.BaseScreen
import com.liomix.mikomi.core.layout.shell.TopBar

/**
 * 「我的」：最终页面本体，一级页没有返回，右上角第一个槽位放设置入口。
 *
 * 版面直接写在这里（不再有 `ProfileContent` 中间层）。内容仍是占位；
 * `onAnimeClick` 还没接上（收藏列表未做），先留着签名维持导航契约。
 */
@Composable
fun ProfileScreen(
    onAnimeClick: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BaseScreen(
        modifier = modifier,
        topBar = {
            TopBar(
                title = "我的",
                firstAction = {
                    IconButton(onClick = onOpenSettings) {
                        MikomiIcon(
                            source = IconSource.Settings,
                            contentDescription = "设置",
                            size = IconSize.Large,
                        )
                    }
                },
            )
        },
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "我的",
            style = MaterialTheme.typography.headlineMedium,
        )
        Spacer(Modifier.height(Theme.spacing.md))
        Text(
            text = "账号与追番的汇总页：登录状态、收藏的作品、最近的观看记录，" +
                "以及右上角通往设置的入口。",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
