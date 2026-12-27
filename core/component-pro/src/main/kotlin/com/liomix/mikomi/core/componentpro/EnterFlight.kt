package com.liomix.mikomi.core.componentpro

import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import com.liomix.mikomi.core.component.Image
import com.liomix.mikomi.core.component.ImageLoadState
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.CoverShape
import com.liomix.mikomi.core.theme.Theme

/** 共享封面两端配对的 key：入口与详情用同一番剧 id 登记，不在两边各写一份字符串 */
private fun enterCoverKey(animeId: String) = "enter-cover:$animeId"

/** 共享标题两端配对的 key：入口有可共享的标题（文字或艺术字）才登记，详情端始终可落地 */
private fun enterTitleKey(animeId: String) = "enter-title:$animeId"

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
        val (enter, exit) = rememberWideContentFade()
        sharedFlightBounds(
            key = enterCoverKey(animeId),
            shape = shape,
            boundsTransform = rememberStandardBoundsTransform(),
            enter = enter,
            exit = exit,
        )
    }
}

/**
 * 入场标题的共享飞行注册口：入口标题（海报卡标题 / 轮播标题 / 热搜艺术字）与详情标题用同一番剧 id 配对。
 *
 * 标题两端字号、颜色、甚至形态（文字 / 艺术字图片）都可以不同，所以只飞容器边界、两端内容交叉淡换，
 * 不缩放文字本身。节奏跟同一入口的封面同一档，两件事同起同落：
 * - 竖版海报入口：沿用宿主默认（进入 `coverEnterMs` 与详情区块入场对齐，返回 `standardMs`）；
 * - 宽幅运营图入口：显式 `standardMs`，与封面的边界飞行同步。
 *
 * 入口没有可共享的标题（如轮播关掉标题显示）就不登记，详情端照常显示自己的标题。
 *
 * @param animeId 番剧 id，两端共用
 * @param coverShape 同一入口封面的形态：只用来对齐飞行节奏
 */
@Composable
fun Modifier.enterTitleFlight(animeId: String, coverShape: CoverShape): Modifier =
    if (coverShape == CoverShape.Wide) {
        val (enter, exit) = rememberWideContentFade()
        sharedFlightBounds(
            key = enterTitleKey(animeId),
            shape = RectangleShape,
            boundsTransform = rememberStandardBoundsTransform(),
            enter = enter,
            exit = exit,
        )
    } else {
        sharedFlightBounds(
            key = enterTitleKey(animeId),
            shape = RectangleShape,
        )
    }

/** 宽幅入口的封面 / 标题共用标准页面节奏：与页面交叉淡入同起同落（同搜索胶囊） */
@Composable
private fun rememberStandardBoundsTransform(): BoundsTransform {
    val motion = Theme.motion
    return remember(motion) {
        BoundsTransform { _, _ ->
            tween(durationMillis = motion.standardMs, easing = motion.enterEasing)
        }
    }
}

/**
 * 宽幅入口两端内容的换场：目标先淡入到实，来源再退场。
 *
 * 两张半透明图交叉叠在一起会透出背后页面（画面发雾、变淡），返回时轮播图最明显；
 * 把两段错开——前 [Theme.motion.quickMs] 来源保持不透明、目标淡入铺实，最后一段才让来源退掉——
 * 任何一帧都有一张实底，只在实底上换画，不发雾也不露底。时长与边界飞行（标准页面时长）对齐。
 */
@Composable
private fun rememberWideContentFade(): Pair<EnterTransition, ExitTransition> {
    val motion = Theme.motion
    return remember(motion) {
        val enter = fadeIn(animationSpec = tween(motion.quickMs, easing = motion.enterEasing))
        val exit = fadeOut(
            animationSpec = tween(
                durationMillis = (motion.standardMs - motion.quickMs).coerceAtLeast(0),
                delayMillis = motion.quickMs,
                easing = motion.enterEasing,
            ),
        )
        enter to exit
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
