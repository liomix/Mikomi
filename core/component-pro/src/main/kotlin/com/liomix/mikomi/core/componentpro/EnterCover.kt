package com.liomix.mikomi.core.componentpro

import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import com.liomix.mikomi.core.component.Image
import com.liomix.mikomi.core.component.ImageLoadState
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.CoverShape
import com.liomix.mikomi.core.theme.Theme

/** 共享封面两端配对的唯一 key：入口与详情用同一番剧 id 登记，不在两边各写一份字符串 */
private fun enterCoverKey(animeId: String) = "enter-cover:$animeId"

/**
 * 入场封面的共享飞行注册口：入口端与详情端都调它，只声明「这张封面在原入口是什么形态」，
 * 怎么飞由这里按几何统一定：
 *
 * - [CoverShape.Poster]：两端同构（2:3 海报 → 2:3 详情封面），整块内容跟着边界等比缩放，
 *   任意进度宽高比恒为 2:3，不会变形；
 * - [CoverShape.Wide]：两端异构（宽幅运营图 → 2:3 详情封面），只飞容器边界、两端内容各自裁切后淡换，
 *   同一张图读起来是取景窗口收窄；节奏取标准页面时长，与页面交叉淡入同步（同搜索胶囊）。
 *
 * 不在 [SharedFlightHost] 里时两个分支都退化成普通内容，不改变外观。
 *
 * @param animeId 番剧 id，两端共用
 * @param coverShape 封面在原入口的形态；详情端传入场素材声明的形态
 * @param shape 飞行中裁切形状，与落点一致（圆角不会在飞行中跳）
 */
@Composable
fun Modifier.enterCoverFlight(
    animeId: String,
    coverShape: CoverShape,
    shape: Shape,
): Modifier = when (coverShape) {
    CoverShape.Poster -> sharedFlightElement(key = enterCoverKey(animeId), shape = shape)
    CoverShape.Wide -> {
        val motion = Theme.motion
        val boundsTransform = remember(motion) {
            BoundsTransform { _, _ ->
                tween(durationMillis = motion.standardMs, easing = motion.enterEasing)
            }
        }
        sharedFlightBounds(
            key = enterCoverKey(animeId),
            shape = shape,
            boundsTransform = boundsTransform,
        )
    }
}

/**
 * 入场封面：首页卡片、搜索结果海报与详情页封面共用的那一张竖版封面。
 *
 * 同一个番剧在两处用同一个 key 登记为共享元素：从首页卡片进详情时，封面按目标尺寸等比放大飞入详情封面区，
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
    EnterCoverFrame(anime = anime, modifier = modifier, coverShape = CoverShape.Poster) {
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
 * [coverShape] 是这张封面在**原入口**的形态（由入场素材声明）：竖版海报走整块缩放，
 * 宽幅运营图走边界飞行，见 [enterCoverFlight]。
 */
@Composable
fun EnterCover(
    anime: Anime,
    modifier: Modifier = Modifier,
    painter: Painter,
    alignment: Alignment = Alignment.Center,
    coverShape: CoverShape = CoverShape.Poster,
) {
    EnterCoverFrame(anime = anime, modifier = modifier, coverShape = coverShape) {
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
    coverShape: CoverShape,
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
                .enterCoverFlight(animeId = anime.id, coverShape = coverShape, shape = shape),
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
