package com.liomix.mikomi.feature.map

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object MapRoute

fun NavGraphBuilder.mapSection(
    onAnimeClick: (animeId: String) -> Unit,
) {
    composable<MapRoute> {
        MapScreen(onAnimeClick = onAnimeClick)
    }
}
