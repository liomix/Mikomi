package com.liomix.mikomi.feature.player

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data class PlayerRoute(
    val animeId: String,
    val episodeId: String,
    /** 集号（从 1 起）：播放页在站点线路里按它定位这一集；默认首集 */
    val episodeNumber: Int = 1,
    /** 详情抽屉选好的源；为空（深链 / 首页直接进入）时播放页按优先级自己选 */
    val sourceId: String? = null,
    /** 详情抽屉选好的线路名；为空时取该源第一条线路 */
    val lineName: String? = null,
)

fun NavGraphBuilder.playerSection(
    onBack: () -> Unit,
    onFullscreenChange: (Boolean) -> Unit = {},
) {
    composable<PlayerRoute> {
        PlayerScreen(
            onBack = onBack,
            onFullscreenChange = onFullscreenChange,
        )
    }
}
