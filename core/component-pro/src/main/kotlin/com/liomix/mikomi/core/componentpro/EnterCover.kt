package com.liomix.mikomi.core.componentpro

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import com.liomix.mikomi.core.component.Image
import com.liomix.mikomi.core.component.ImageLoadState
import com.liomix.mikomi.core.model.Anime

/**
 * 入场封面：首页卡片与详情页封面共用的那一张竖版封面。
 *
 * 同一个番剧在两处用同一个 key 登记为共享元素：从首页进详情时，封面按目标尺寸等比放大飞入详情封面区，
 * 飞入时长与详情页区块入场对齐（`Motion.coverEnterMs`），落地时入场正好播完；返回时等比缩小飞回首页，
 * 沿用标准页面转场时长。两端共用 [AnimeCardDefaults.CoverAspectRatio]，
 * 任意进度下宽高比恒为 2:3，所以缩放始终等比、不会变形。
 *
 * 不在 `SharedFlightHost` 里时（预览、其他页面）退化成普通封面，行为不变。
 */
@Composable
fun EnterCover(
    anime: Anime,
    modifier: Modifier = Modifier,
    onLoadStateChange: ((ImageLoadState) -> Unit)? = null,
) {
    EnterCoverFrame(anime = anime, modifier = modifier) {
        Image(
            model = anime.coverImageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            onLoadStateChange = onLoadStateChange,
        )
    }
}

/**
 * 已持有同一份 [Painter]（如详情页封面与模糊背景共用一次加载）时的入口。
 *
 * [alignment] 用于宽幅横图裁进竖版封面时选裁切窗口（人物在右侧就贴右），默认居中。
 */
@Composable
fun EnterCover(
    anime: Anime,
    modifier: Modifier = Modifier,
    painter: Painter,
    alignment: Alignment = Alignment.Center,
) {
    EnterCoverFrame(anime = anime, modifier = modifier) {
        Image(
            painter = painter,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = alignment,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun EnterCoverFrame(
    anime: Anime,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    // 飞行期间落点不画任何占位/底色，直接透出页面背景；共享封面落地时由目标内容无缝接管
    Box(
        modifier = modifier
            .aspectRatio(AnimeCardDefaults.CoverAspectRatio)
            .clip(shape),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .sharedFlightElement(key = "enter-cover:${anime.id}", shape = shape),
        ) {
            content()
        }
    }
}

/**
 * 入场封面与详情头部背景共用的一张图：优先 coverUrl（首页卡片已加载并落盘），
 * 缺失才退回横幅图。同一份来源，详情头部不用再等另一张未缓存的图。
 */
val Anime.coverImageUrl: String?
    get() = coverUrl ?: bannerUrl
