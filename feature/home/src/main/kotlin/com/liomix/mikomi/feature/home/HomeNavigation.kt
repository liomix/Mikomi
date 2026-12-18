package com.liomix.mikomi.feature.home

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/**
 * 导航契约：feature 只对外暴露「路由类型 + 一个 NavGraphBuilder 扩展」。
 * app 层不需要知道这里有 ViewModel、更没有权限碰内部文件。
 */
@Serializable
data object HomeRoute

fun NavGraphBuilder.homeSection(
    onAnimeClick: (animeId: String) -> Unit,
    onPlayEpisode: (animeId: String, episodeId: String) -> Unit,
    onProfileClick: () -> Unit,
) {
    composable<HomeRoute> {
        HomeScreen(
            onAnimeClick = onAnimeClick,
            onPlayEpisode = onPlayEpisode,
            onProfileClick = onProfileClick,
        )
    }
}
