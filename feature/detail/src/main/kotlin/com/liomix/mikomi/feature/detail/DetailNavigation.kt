package com.liomix.mikomi.feature.detail

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.liomix.mikomi.core.componentpro.SharedElementHost
import com.liomix.mikomi.core.model.AnimePreview
import com.liomix.mikomi.core.model.CoverCrop
import com.liomix.mikomi.core.model.CoverShape
import com.liomix.mikomi.core.model.posterSharedElementKey
import kotlinx.serialization.Serializable

/**
 * 类型安全路由：参数就是构造函数参数，不拼 "detail/{id}" 字符串，
 * 也就没有 key 拼错、类型错位这类运行时崩溃。
 */
@Serializable
data class DetailRoute(
    val animeId: String,
    /** 入口卡片点进来时携带的入场素材：首帧就能画出真实头部，不需要骨架屏过渡 */
    val previewTitle: String? = null,
    val previewCoverUrl: String? = null,
    val previewBannerUrl: String? = null,
    /**
     * 入场封面在原入口的形态：竖版海报（与详情封面同构）或宽幅运营图（轮播 / 热搜，异构）。
     * 共享封面转场据此选「整块缩放」还是「边界共享元素转场」；没有入场预览时无意义。
     */
    val previewCoverShape: CoverShape = CoverShape.Poster,
    /**
     * 入场素材的共享元素转场归属 key（如 `carousel:carousel-01` / `search-hot:xxx` / `poster:xxx`）：
     * 由入口发给具体条目、随路由带来，详情页只按它配对；没有入场预览时为 null（不登记共享元素转场）。
     */
    val previewSharedElementKey: String? = null,
    /**
     * 入场封面在详情头部的横向取景中心（0..1，见 [com.liomix.mikomi.core.model.CoverCrop]）：
     * 不同入口的图尺寸不同、裁掉的比例和主体位置都不同，由入口随素材一起声明；没带时按居中。
     */
    val previewCropX: Float? = null,
) {
    /** 从任一封面入口上交的入场素材直接构造详情路由 */
    constructor(preview: AnimePreview) : this(
        animeId = preview.animeId,
        previewTitle = preview.title,
        previewCoverUrl = preview.coverUrl,
        previewBannerUrl = preview.bannerUrl,
        previewCoverShape = preview.coverShape,
        previewSharedElementKey = preview.sharedElementKey,
        previewCropX = preview.coverCrop.horizontal,
    )

    /** 路由里拆开的预览字段拼回一份入场素材；没有预览（个人页 / 地图等入口）时为 null */
    val preview: AnimePreview?
        get() = previewTitle?.let { title ->
            AnimePreview(
                animeId = animeId,
                // 旧路由（升级前保存的）没带归属时退回海报卡归属：只影响共享元素转场，预览展示照常
                sharedElementKey = previewSharedElementKey ?: posterSharedElementKey(animeId),
                title = title,
                coverUrl = previewCoverUrl,
                bannerUrl = previewBannerUrl,
                coverShape = previewCoverShape,
                coverCrop = previewCropX?.let { CoverCrop(it) } ?: CoverCrop.Center,
            )
        }
}

fun NavGraphBuilder.detailSection(
    onPlayEpisode: (
        animeId: String,
        episodeId: String,
        episodeNumber: Int,
        sourceId: String,
        lineName: String,
    ) -> Unit,
) {
    composable<DetailRoute> {
        // 详情是封面落点页：共享元素放大进入用 detailCoverEnterMs（与详情区块入场同窗），
        // 返回与同层联动走 standardMs
        SharedElementHost(animatedVisibilityScope = this, coverTarget = true) {
            DetailScreen(
                onPlayEpisode = onPlayEpisode,
            )
        }
    }
}
