package com.liomix.mikomi.core.componentpro

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.liomix.mikomi.core.component.Image
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.core.model.Anime

object AnimeCardDefaults {
    /** 竖版封面宽高比（2:3），卡片与加载骨架共用同一比例 */
    const val CoverAspectRatio = 2f / 3f
}

/**
 * 番剧卡片：竖版封面 + 单行标题，整卡可点。
 *
 * 业务通用组件：认识 [Anime]，但不知道任何页面布局与网格列数——尺寸完全由外部
 * （例如网格的单元格约束）传进来。封面统一走 [Image]，没有 URL 时保留淡底占位。
 *
 * @param anime 要展示的番剧
 * @param onClick 点击整卡
 */
@Composable
fun AnimeCard(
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
            model = anime.coverUrl ?: anime.bannerUrl,
            // 下面的标题就是它的名字，读屏读一次
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(AnimeCardDefaults.CoverAspectRatio)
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
