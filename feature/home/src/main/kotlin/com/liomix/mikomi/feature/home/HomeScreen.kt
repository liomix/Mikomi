package com.liomix.mikomi.feature.home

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
 * 首页：最终页面本体，版面直接写在这里。
 *
 * 不再有 `HomeContent` 中间层 —— 一屏只有一份版面，多拆一层只是让「改一个标题」要跨两个文件。
 * 需要为 `@Preview` 或多种状态各出一版时，才把版面拆成一个无状态函数，否则不拆。
 *
 * 现在仍是占位：整屏只有标题 + 一段介绍。回调参数属于导航契约的一部分，先保留签名；
 * 接数据时 `hiltViewModel()` 与 `collectAsStateWithLifecycle()` 也加在这个函数里。
 */
@Composable
fun HomeScreen(
    onAnimeClick: (String) -> Unit,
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
            text = "首页",
            style = MaterialTheme.typography.headlineMedium,
        )
        Spacer(Modifier.height(Theme.spacing.md))
        Text(
            text = "打开 App 的第一屏：顶部一张大图推荐今晚值得看的一部，" +
                "往下接继续观看，再往下是本季热门的竖版海报墙。",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
