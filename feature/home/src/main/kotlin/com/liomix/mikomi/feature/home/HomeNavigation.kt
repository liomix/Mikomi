package com.liomix.mikomi.feature.home

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.liomix.mikomi.core.componentpro.motion.SharedElementHost
import com.liomix.mikomi.core.model.AnimePreview
import kotlinx.serialization.Serializable

/**
 * 导航契约：feature 只对外暴露「路由类型 + 一个 NavGraphBuilder 扩展」。
 * app 层不需要知道这里有 ViewModel、更没有权限碰内部文件。
 */
@Serializable
data object HomeRoute

fun NavGraphBuilder.homeSection(
    onAnimeClick: (AnimePreview) -> Unit,
    onPlayEpisode: (animeId: String, episodeId: String) -> Unit,
    onProfileClick: () -> Unit,
    onSearchClick: () -> Unit,
) {
    composable<HomeRoute> {
        SharedElementHost(animatedVisibilityScope = this) {
            HomeScreen(
                onAnimeClick = onAnimeClick,
                onPlayEpisode = onPlayEpisode,
                onProfileClick = onProfileClick,
                onSearchClick = onSearchClick,
            )
        }
    }
}
