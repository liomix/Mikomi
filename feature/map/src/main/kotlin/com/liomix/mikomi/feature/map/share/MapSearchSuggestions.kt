package com.liomix.mikomi.feature.map.share

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.designsystem.IconSize
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.feature.map.data.MapSearchHit

/** 建议列表最多这么高：再多就把地图整个盖住了 */
private val SuggestionListMaxHeight = 360.dp

/** 建议条目里缩略图的边长 */
private val ThumbSize = 36.dp

/**
 * 搜索建议面板：挂在 [SearchBox][com.liomix.mikomi.core.component.SearchBox] 下方，
 * 三类命中（城市 / 地标 / 作品）用同一套行。
 *
 * 三种「空」必须分开说，否则用户会以为搜错了：
 * - [searching]：正在检索 → 转圈；
 * - `!ready`：地图数据还没到位 → 「还不能搜」，不是「没有」；
 * - 有关键词但没命中 → 「没有找到相关作品」。
 *
 * 内容换一套就滚回顶部：输入关键词后的新结果下标同样从 0 开始，
 * 沿用旧滚动位置会让人以为「搜了但没结果」。
 *
 * @param query 当前输入，只用来区分「没输入」和「没搜到」
 * @param hits 建议条目：没输入时是「最近更新」的作品，输入后是检索命中
 * @param searching 是否正在检索
 * @param ready 页面脚本是否就绪
 */
@Composable
fun MapSearchSuggestions(
    query: String,
    hits: List<MapSearchHit>,
    searching: Boolean,
    ready: Boolean,
    onHitClick: (MapSearchHit) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = SuggestionListMaxHeight),
        shape = RoundedCornerShape(Theme.spacing.lg),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = Theme.elevation.floating,
    ) {
        when {
            hits.isNotEmpty() -> {
                val listState = rememberLazyListState()
                LaunchedEffect(hits) {
                    if (hits.isNotEmpty()) runCatching { listState.scrollToItem(0) }
                }
                LazyColumn(state = listState, contentPadding = PaddingValues(vertical = Theme.spacing.xs)) {
                    items(
                        items = hits,
                        // 用「类型 + 命中下标」而不是列表位置：同一部作品可能既是城市又是作品
                        key = { "${it.kind}-${it.index}" },
                        contentType = { it.kind },
                    ) { hit ->
                        SuggestionRow(hit = hit) { onHitClick(hit) }
                    }
                }
            }

            searching -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Theme.spacing.lg),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(IconSize.Medium.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            !ready -> Placeholder(text = "地图还在加载，暂时搜不了")

            query.isNotBlank() -> Placeholder(text = "没有找到相关作品")
        }
    }
}

@Composable
private fun Placeholder(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Theme.spacing.lg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 单条建议。三类命中的展示口径不同：
 * - 城市：定位图标 + 城市名，点了整块地图移过去；
 * - 地标：实拍图 + 地标名 + 所属作品，点了落到这个点的坐标；
 * - 作品：封面 + 作品名 + 原名 + `城市 · N 个地标`，点了缩放到该作品的范围。
 */
@Composable
private fun SuggestionRow(hit: MapSearchHit, onClick: () -> Unit) {
    val meta = if (hit.isCity) {
        "城市 · 点击定位"
    } else {
        listOfNotNull(hit.city.ifBlank { null }, hit.points.takeIf { it > 0 }?.let { "$it 个地标" })
            .joinToString(" · ")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            // 条目里已经有三行字，竖向再留 8 会让长列表一屏只装得下五六条
            .padding(horizontal = Theme.spacing.md, vertical = Theme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumbnail(hit)
        Spacer(Modifier.width(Theme.spacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = hit.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (hit.subtitle.isNotBlank()) {
                Text(
                    text = hit.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 城市条目没有图，给一个定位图标兜底；其余用实拍图 / 封面 */
@Composable
private fun Thumbnail(hit: MapSearchHit) {
    val shape = RoundedCornerShape(Theme.spacing.sm)
    if (hit.isCity || hit.cover.isBlank()) {
        Box(
            modifier = Modifier
                .size(ThumbSize)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            MikomiIcon(
                source = IconSource.MapPin,
                contentDescription = null,
                size = IconSize.Medium,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        AsyncImage(
            model = hit.cover,
            contentDescription = null,
            modifier = Modifier
                .size(ThumbSize)
                .clip(shape),
            contentScale = ContentScale.Crop,
        )
    }
}
