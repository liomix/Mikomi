package com.liomix.mikomi.feature.home.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.liomix.mikomi.core.componentpro.Image
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.feature.home.R

/** 海报封面宽高比，固定比例不先测再定尺寸 */
private const val PosterAspectRatio = 2f / 3f

private const val PosterContentType = "poster"

/**
 * 首页动漫区：网格里的海报墙条目，由 `HomeScreen` 编排进 `GridLayout`。
 *
 * 只是网格内容的一段，不承担页面职责（不拿 ViewModel / 不拿滚动状态 / 不管顶栏与留白）：
 * 给一组 [items] 就按 id 稳定复用，单行标题、点按回调 id。
 */
fun LazyGridScope.HomeAniSection(
    items: List<Anime>,
    onAnimeClick: (String) -> Unit,
) {
    items(
        items = items,
        key = { it.id },
        contentType = { PosterContentType },
    ) { anime ->
        PosterCard(
            anime = anime,
            onClick = { onAnimeClick(anime.id) },
        )
    }
}

/** 海报卡：竖版封面 + 单行标题。只在本模块用，暂不下沉到业务通用层 */
@Composable
private fun PosterCard(
    anime: Anime,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier = modifier
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Image(
            // 没有封面 URL 时退回本地模拟封面，接真实数据后可去掉这层兜底
            model = anime.coverUrl ?: anime.bannerUrl ?: R.drawable.profile_avatar,
            // 下面的标题就是它的名字，读屏读一次
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(PosterAspectRatio)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clip(shape),
        )
        Spacer(Modifier.height(Theme.spacing.xs))
        Text(
            text = anime.title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
