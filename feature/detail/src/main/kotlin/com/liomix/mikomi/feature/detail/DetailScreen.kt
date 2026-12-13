package com.liomix.mikomi.feature.detail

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
 * 详情：最终页面本体，版面直接写在这里（不再有 `DetailContent` 中间层）。
 *
 * 现在仍是占位（标题 + 一段介绍）。回调参数属于导航契约的一部分，先保留签名；
 * 接数据时 `hiltViewModel()` 与 `collectAsStateWithLifecycle()` 也加在这个函数里。
 */
@Composable
fun DetailScreen(
    onBack: () -> Unit,
    onPlayEpisode: (animeId: String, episodeId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(Theme.spacing.xl),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "详情",
            style = MaterialTheme.typography.headlineMedium,
        )
        Spacer(Modifier.height(Theme.spacing.md))
        Text(
            text = "单部作品的主页面：大图与封面、简介、评分和收藏按钮，下面是按话数排好的剧集列表，" +
                "点任意一话直接开始播放。",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
