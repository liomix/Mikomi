package com.liomix.mikomi.feature.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.liomix.mikomi.core.designsystem.Theme

/**
 * 巡礼：最终页面本体，版面直接写在这里（不再有 `MapContent` 中间层）。
 *
 * 现在仍是占位（标题 + 一段介绍）。回调参数属于导航契约的一部分，先保留签名；
 * 接数据时 `hiltViewModel()` 与 `collectAsStateWithLifecycle()` 也加在这个函数里。
 */
@Composable
fun MapScreen(
    onAnimeClick: (animeId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(Theme.spacing.xl),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "圣地巡礼",
            style = MaterialTheme.typography.headlineMedium,
        )
        Spacer(Modifier.height(Theme.spacing.md))
        Text(
            text = "把番剧里的取景地标到地图上。点开一个地点，能看到它出现在哪部作品、" +
                "哪一话，以及实景照片和去过的人留下的记录。",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
