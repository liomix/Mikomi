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
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import com.liomix.mikomi.core.component.Image
import com.liomix.mikomi.core.component.ImageLoadState
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.CoverCrop
import com.liomix.mikomi.core.model.CoverShape
import com.liomix.mikomi.core.model.sharedElementKey
import com.liomix.mikomi.core.theme.Theme

/**
 * 共享封面两端配对的 key：只认入口发给「具体条目」的归属 [sharedElementKey]，不按番剧 id 猜。
 *
 * 同一部番剧可能同时出现在轮播、海报网格、热搜里，轮播也可能换图再上一张——
 * 归属唯一，各入口的封面 / 标题才不会互相配对、互相拖进转场。形态只决定怎么变，不负责区分身份。
 */
private fun sharedCoverKey(sharedElementKey: String) = "shared-cover:$sharedElementKey"

/** 共享标题两端配对的 key：与封面共用同一份归属 key（只有宽幅入口参与标题共享） */
private fun sharedTitleKey(sharedElementKey: String) = "shared-title:$sharedElementKey"

/**
 * 封面的共享元素转场注册口：入口端与详情端都调它，只声明「这个入口的这张封面是什么形态」，
 * 具体怎么变由这里按几何统一定：
 *
 * - [CoverShape.Poster]：两端同构（2:3 海报 → 2:3 详情封面），共享元素整块随边界等比缩放，
 *   任意进度宽高比恒为 2:3，不会变形；
 * - [CoverShape.Wide]：两端异构（宽幅运营图 → 2:3 详情封面），只共享边界、两端内容各自裁切后淡换，
 *   同一张图读起来是取景窗口收窄；节奏取标准页面时长，与页面交叉淡入同步（同搜索胶囊）。
 *
 * 不在 [SharedElementHost] 里时两个分支都退化成普通内容，不改变外观。
 *
 * @param sharedElementKey 入口条目的归属 key，两端共用（见 `AnimePreview.sharedElementKey`）
 * @param coverShape 封面在原入口的形态
 * @param shape 转场中裁切形状，与落点一致（圆角不会在转场中跳）
 */
@Composable
fun Modifier.sharedCoverElement(
    sharedElementKey: String,
    coverShape: CoverShape,
    shape: Shape,
): Modifier = when (coverShape) {
    CoverShape.Poster -> sharedElementNode(
        key = sharedCoverKey(sharedElementKey),
        shape = shape,
    )
    CoverShape.Wide -> {
        val (enter, exit) = rememberSharedBoundsFade()
        sharedBoundsNode(
            key = sharedCoverKey(sharedElementKey),
            shape = shape,
            boundsTransform = rememberStandardBoundsTransform(),
            enter = enter,
            exit = exit,
        )
    }
}

/**
 * 标题的共享元素转场注册口：**只参与宽幅入口**（轮播标题 / 热搜艺术字）与详情标题的配对。
 *
 * 等比海报入口只有封面整块缩放，标题不动：海报卡标题在封面下方的页面上、字号与颜色也不同，
 * 跟着位移反而像两行字在中间换位；传 [CoverShape.Poster]（或任何非宽幅形态 / 没有入场素材）时
 * 直接返回 this，不登记、不改动标题，详情端传了同一个形态也自然落空、照常原位显示。
 *
 * 宽幅入口的标题两端字号、颜色、甚至形态（文字 / 艺术字图片）都可以不同，所以只共享边界、
 * 两端内容在实底上换画，不缩放文字本身，节奏与同一入口的封面同起同落（标准页面时长）。
 * 入口没有可共享的标题（如轮播关掉标题显示）就不登记，详情端照常显示自己的标题。
 *
 * @param sharedElementKey 入口条目的归属 key，两端共用；null（没有入场预览）时不登记
 * @param coverShape 同一入口封面的形态：只有宽幅形态才让标题参与
 */
@Composable
fun Modifier.sharedTitleElement(sharedElementKey: String?, coverShape: CoverShape): Modifier {
    if (sharedElementKey == null || coverShape != CoverShape.Wide) return this
    val (enter, exit) = rememberSharedBoundsFade()
    return sharedBoundsNode(
        key = sharedTitleKey(sharedElementKey),
        shape = RectangleShape,
        boundsTransform = rememberStandardBoundsTransform(),
        enter = enter,
        exit = exit,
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
 * 宽幅入口两端内容的换场：**整个边界变化期间保持来源内容不动，最后一段才换到目标内容**。
 *
 * 两张半透明图交叉叠在一起会透出背后页面（画面发雾、变淡）；而目标内容过早淡入，
 * 又会让最终形态（如返回时的热搜卡片）在转场结束前就提前显形、看起来像叠了一层图。
 * 现在前 `standardMs - quickMs` 保持来源不透明、仅边界在变；最后 `quickMs` 才在实底上完成换画，
 * 目标内容铺满的瞬间正好等于转场结束。时长与边界共享（标准页面时长）对齐。
 */
@Composable
private fun rememberSharedBoundsFade(): Pair<EnterTransition, ExitTransition> {
    val motion = Theme.motion
    return remember(motion) {
        val swapDelayMs = (motion.standardMs - motion.quickMs).coerceAtLeast(0)
        val swapMs = (motion.standardMs - swapDelayMs).coerceAtLeast(0)
        val enter = fadeIn(
            animationSpec = tween(
                durationMillis = swapMs,
                delayMillis = swapDelayMs,
                easing = motion.enterEasing,
            ),
        )
        val exit = fadeOut(
            animationSpec = tween(
                durationMillis = swapMs,
                delayMillis = swapDelayMs,
                easing = motion.enterEasing,
            ),
        )
        enter to exit
    }
}

/**
 * 共享封面：首页卡片、搜索结果海报、收藏海报与详情页封面共用的那一张竖版封面。
 *
 * 同一个番剧在两处用同一个 key 登记为共享元素：从卡片进详情时，封面按目标尺寸等比放大到详情封面区，
 * 时长与详情页区块入场对齐（`Motion.detailCoverEnterMs`），落地时入场正好播完；返回时等比缩小回卡片，
 * 沿用标准页面转场时长。两端共用 [AnimeCardDefaults.CoverAspectRatio]，
 * 任意进度下宽高比恒为 2:3，所以缩放始终等比、不会变形。
 *
 * 不在 `SharedElementHost` 里时（预览、其他页面）退化成普通封面，行为不变。
 */
@Composable
fun SharedCover(
    anime: Anime,
    modifier: Modifier = Modifier,
    onLoadStateChange: ((ImageLoadState) -> Unit)? = null,
    sharedElementKey: String? = anime.sharedElementKey,
) {
    SharedCoverFrame(
        modifier = modifier,
        coverShape = CoverShape.Poster,
        sharedElementKey = sharedElementKey,
    ) {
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
 * @param sharedElementKey 入口条目的归属 key（两端共用；没有入场预览时传 null，不登记共享元素转场）
 * @param coverShape 同一入口封面的形态：只有宽幅形态才让标题参与
 * @param alignment 宽幅横图裁进竖版封面时的取景对齐
 */
@Composable
fun SharedCover(
    anime: Anime,
    modifier: Modifier = Modifier,
    painter: Painter,
    alignment: Alignment = Alignment.Center,
    coverShape: CoverShape = CoverShape.Poster,
    sharedElementKey: String? = anime.sharedElementKey,
) {
    SharedCoverFrame(
        modifier = modifier,
        coverShape = coverShape,
        sharedElementKey = sharedElementKey,
    ) {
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
private fun SharedCoverFrame(
    modifier: Modifier,
    coverShape: CoverShape,
    sharedElementKey: String?,
    content: @Composable () -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    // 转场期间落点不画任何占位/底色，直接透出页面背景；共享封面落地时由目标内容无缝接管
    Box(
        modifier = modifier
            .aspectRatio(AnimeCardDefaults.CoverAspectRatio)
            .clip(shape),
    ) {
        // 没有可配对的归属（如直接从个人页 / 地图进详情）就不登记，免得和别处的同番剧封面误配
        val sharedModifier = if (sharedElementKey != null) {
            Modifier.sharedCoverElement(sharedElementKey = sharedElementKey, coverShape = coverShape, shape = shape)
        } else {
            Modifier
        }
        // 圆角裁切同样挂在共享节点本身上：共享元素转场把节点提到 overlay 时父级 clip 不再跟随，
        // 节点自带 clip(shape) 才能让等比封面与宽幅入口两端都保持圆角、不露出直角边
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(sharedModifier)
                .clip(shape),
        ) {
            content()
        }
    }
}

/**
 * 把入口声明的横向取景中心（0..1，0 贴左 / 0.5 居中 / 1 贴右）换算成图片的对齐参数。
 *
 * [BiasAlignment] 的取值域是 -1..1（0 才是居中），这是唯一做这次换算的地方：
 * 业务侧只写 0..1 比例，展示层统一经这里用；入口卡片与详情封面共用同一份，转场缩窄时裁的是同一块画面。
 */
fun CoverCrop.toImageAlignment(): Alignment =
    BiasAlignment(horizontalBias = horizontal * 2f - 1f, verticalBias = 0f)

/**
 * 入场封面与详情头部背景共用的一张图：优先 coverUrl（首页卡片已加载并落盘），
 * 缺失才退回横幅图。同一份来源，详情头部不用再等另一张未缓存的图。
 */
val Anime.coverImageUrl: String?
    get() = coverUrl ?: bannerUrl
