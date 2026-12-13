package com.liomix.mikomi.feature.detail

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/**
 * 类型安全路由：参数就是构造函数参数，不拼 "detail/{id}" 字符串，
 * 也就没有 key 拼错、类型错位这类运行时崩溃。
 */
@Serializable
data class DetailRoute(val animeId: String)

fun NavGraphBuilder.detailSection(
    onBack: () -> Unit,
    onPlayEpisode: (animeId: String, episodeId: String) -> Unit,
) {
    composable<DetailRoute> {
        DetailScreen(
            onBack = onBack,
            onPlayEpisode = onPlayEpisode,
        )
    }
}
