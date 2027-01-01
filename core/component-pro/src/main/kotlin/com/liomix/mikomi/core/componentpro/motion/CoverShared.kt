package com.liomix.mikomi.core.componentpro.motion

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import com.liomix.mikomi.core.component.Image
import com.liomix.mikomi.core.component.ImageLoadState
import com.liomix.mikomi.core.componentpro.AnimeCardDefaults
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.CoverCrop
import com.liomix.mikomi.core.model.CoverShape
import com.liomix.mikomi.core.model.resolvedCoverUrl
import com.liomix.mikomi.core.model.sharedElementKey

/**
 * Cover 封面族：竖版海报（2:3）的两端同构共享。
 *
 * 同一张封面在入口卡片与落点（详情左侧封面、或其他网格页的同一张卡）之间整块随边界等比变形，
 * 内容不换场（走 `sharedElement`）；[sharedElementKey] 直接用入口归属 key（`cover:<animeId>`）。
 * 圆角裁切挂在共享节点本身上：转场中节点被提到 overlay 时父级 clip 不再跟随。
 *
 * @param sharedElementKey 入口发给具体条目的归属 key，两端共用
 * @param shape 转场中的裁切形状（与落点一致，圆角不会在转场中跳）
 */
@Composable
fun Modifier.sharedCoverElement(
    sharedElementKey: String,
    shape: Shape,
): Modifier = sharedElementNode(
    key = sharedElementKey,
    shape = shape,
    boundsTransform = rememberSharedElementBoundsTransform(),
)

/**
 * 共享封面：首页卡片、搜索结果海报、收藏海报与详情页封面共用的那一张竖版封面。
 *
 * 形态由 [CoverShape] 选族：`Portrait` 走 [sharedCoverElement]（Cover，整块变形），
 * `Wide` 走 [sharedBannerElement]（Banner，边界变形 + 末段换画）；节奏与 key 都由族决定，
 * 调用方只声明「这张封面是什么形态、归属哪个条目」。
 *
 * 两端共用 [AnimeCardDefaults.CoverAspectRatio]，任意进度下竖版宽高比恒为 2:3，等比缩放不变形。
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
 * @param coverShape 同一入口封面的形态：决定走 Cover 族还是 Banner 族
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
    // 没有可配对的归属（如直接从个人页 / 地图进详情）就不登记，免得和别处的同番剧封面误配
    val sharedModifier = if (sharedElementKey != null) {
        when (coverShape) {
            CoverShape.Portrait -> Modifier.sharedCoverElement(
                sharedElementKey = sharedElementKey,
                shape = shape,
            )
            CoverShape.Wide -> Modifier.sharedBannerElement(
                sharedElementKey = sharedElementKey,
                shape = shape,
            )
        }
    } else {
        Modifier
    }
    // 尺寸、共享节点、圆角裁切收在同一个节点上，去掉外层多余的一层 Box 和一次 clip。
    // 圆角裁切必须挂在共享节点本身上：共享元素转场把节点提到 overlay 时父级 clip 不再跟随，
    // 节点自带 clip(shape) 才能让等比封面与宽幅入口两端都保持圆角、不露出直角边
    Box(
        modifier = modifier
            .aspectRatio(AnimeCardDefaults.CoverAspectRatio)
            .then(sharedModifier)
            .clip(shape),
    ) {
        content()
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
