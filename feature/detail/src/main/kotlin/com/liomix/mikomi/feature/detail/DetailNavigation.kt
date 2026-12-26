package com.liomix.mikomi.feature.detail

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.liomix.mikomi.core.componentpro.SharedFlightHost
import kotlinx.serialization.Serializable

/**
 * 类型安全路由：参数就是构造函数参数，不拼 "detail/{id}" 字符串，
 * 也就没有 key 拼错、类型错位这类运行时崩溃。
 */
@Serializable
data class DetailRoute(
    val animeId: String,
    /** 首页卡片点进来时携带的入场封面与已知标题：首帧就能画出真实头部，不需要骨架屏过渡 */
    val previewTitle: String? = null,
    val previewCoverUrl: String? = null,
    val previewBannerUrl: String? = null,
)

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
        SharedFlightHost(animatedVisibilityScope = this) {
            DetailScreen(
                onPlayEpisode = onPlayEpisode,
            )
        }
    }
}
