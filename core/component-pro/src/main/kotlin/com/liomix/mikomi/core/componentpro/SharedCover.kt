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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Image
import com.liomix.mikomi.core.component.ImageLoadState
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.CoverCrop
import com.liomix.mikomi.core.model.CoverShape
import com.liomix.mikomi.core.model.resolvedCoverUrl
import com.liomix.mikomi.core.model.sharedElementKey
import com.liomix.mikomi.core.theme.Motion
import com.liomix.mikomi.core.theme.Theme
import kotlin.math.roundToInt

/**
 * 共享封面两端配对的 key：只认入口发给「具体条目」的归属 [sharedElementKey]，不按番剧 id 猜。
 *
 * 同一部番剧可能同时出现在轮播、海报网格、热搜里，轮播也可能换图再上一张——
 * 归属唯一，各入口的封面 / 标题才不会互相配对、互相拖进转场。形态只决定怎么变，不负责区分身份。
 */
private fun sharedCoverKey(sharedElementKey: String) = "shared-cover:$sharedElementKey"

/** 共享标题 key：与封面同一归属；详情只对宽幅入口发标题 key，海报网格族之间才互配 */
private fun sharedTitleKey(sharedElementKey: String) = "shared-title:$sharedElementKey"

/**
 * 标题共享边界：传 key 才登记，null 跳过。
 * 网格族卡片发海报 key（族内互配），详情只对 Wide 发 key（不和海报标题配）。
 */
@Composable
fun Modifier.sharedTitleElement(sharedElementKey: String?): Modifier {
    if (sharedElementKey == null) return this
    val (enter, exit) = rememberSharedBoundsFade()
    return sharedBoundsNode(
        key = sharedTitleKey(sharedElementKey),
        shape = RectangleShape,
        boundsTransform = rememberStandardBoundsTransform(),
        enter = enter,
        exit = exit,
    )
}

/**
 * 宽幅入口（轮播 / 热搜）的标题共享边界：与同入口的宽幅封面同一条距离自适应节奏。
 * 热搜有多张卡片、各卡片离详情落点远近不同，节奏由起终点几何决定，不按入口或卡片位置写死。
 */
@Composable
fun Modifier.sharedWideTitleElement(sharedElementKey: String?): Modifier {
    if (sharedElementKey == null) return this
    val (enter, exit) = rememberSharedBoundsFade()
    return sharedBoundsNode(
        key = sharedTitleKey(sharedElementKey),
        shape = RectangleShape,
        boundsTransform = rememberDistanceBoundsTransform(),
        enter = enter,
        exit = exit,
    )
}

/**
 * 封面的共享元素转场注册口：入口端与详情端都调它，只声明「这个入口的这张封面是什么形态」，
 * 具体怎么变由这里按几何统一定：
 *
 * - [CoverShape.Portrait]：两端同构（2:3 海报 → 2:3 详情封面），共享元素整块随边界等比缩放，
 *   任意进度宽高比恒为 2:3，不会变形；
 * - [CoverShape.Wide]：两端异构（宽幅运营图 → 2:3 详情封面），只共享边界、两端内容各自裁切后淡换，
 *   同一张图读起来是取景窗口收窄；边界时长按这次转场的实际行程深度在 [Motion.standardMs]..[Motion.detailCoverEnterMs]
 *   内自适应（靠上短、靠下长），不低于标准时长：宽幅换画与页面交叉淡入按标准时长收尾时边界仍在收尾，
 *   不会先停住再换画；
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
    CoverShape.Portrait -> sharedElementNode(
        key = sharedCoverKey(sharedElementKey),
        shape = shape,
    )
    CoverShape.Wide -> {
        val (enter, exit) = rememberSharedBoundsFade()
        sharedBoundsNode(
            key = sharedCoverKey(sharedElementKey),
            shape = shape,
            boundsTransform = rememberDistanceBoundsTransform(),
            enter = enter,
            exit = exit,
        )
    }
}

/**
 * 宽幅入口封面 / 标题共用的行程自适应边界节奏：轮播只有一个固定位置，热搜有多张卡片且受历史区、
 * 滚动影响各在不同位置 —— 时长只看这次转场真实的起终点矩形，不按入口类型或卡片序号给令牌。
 *
 * 宽幅落点（详情封面 / 标题）都贴着屏幕顶部，行程由「两端矩形里更靠下的那个中心离屏幕顶部的
 * 垂直深度」决定，按屏幕高度归一：卡片在页面里越靠下、要走的路越长。同一张卡片的封面与标题
 * 在卡片内垂直居中、得到同一份深度，不会出现封面先到、标题后到的错拍。
 *
 * 时长在 [Motion.standardMs]（靠上，贴近原有标准节奏）到 [Motion.detailCoverEnterMs]（靠到底部）
 * 之间线性取值，曲线仍取 [Motion.enterEasing]。下限压在标准时长而不是更短：宽幅换画时间表与
 * 页面交叉淡入都按 `standardMs` 收尾，边界若先结束会变成「停住后再叠化」的顿挫；
 * 现在靠上的卡片不再抢拍，越靠下越从容，换画在 240ms 内完成时边界仍在连续移动。
 */
@Composable
private fun rememberDistanceBoundsTransform(): BoundsTransform {
    val motion = Theme.motion
    val density = LocalDensity.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    return remember(motion, density, screenHeightDp) {
        val screenHeightPx = with(density) { screenHeightDp.dp.toPx() }.coerceAtLeast(1f)
        val minMs = motion.standardMs
        val maxMs = motion.detailCoverEnterMs
        BoundsTransform { initial, target ->
            // 两端里更靠下的中心深度：来源与返回对称，同一张卡片的封面 / 标题拿到同一份度量
            val depth = maxOf(initial.center.y, target.center.y)
            val fraction = (depth / screenHeightPx).coerceIn(0f, 1f)
            val durationMs = (minMs + (maxMs - minMs) * fraction).roundToInt()
            tween(durationMillis = durationMs, easing = motion.enterEasing)
        }
    }
}

/** 网格族标题的边界节奏：标准页面时长，与页面交叉淡入同起同落 */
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
 * 目标内容铺满的瞬间正好等于标准时长结束。宽幅边界按距离可能提前落位，但换画仍收在标准时长末尾，
 * 与页面交叉淡入同一拍结束。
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
        coverShape = CoverShape.Portrait,
        sharedElementKey = sharedElementKey,
    ) {
        Image(
            model = anime.resolvedCoverUrl,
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
    coverShape: CoverShape = CoverShape.Portrait,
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

