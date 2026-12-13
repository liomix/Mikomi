package com.liomix.mikomi.feature.player

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data class PlayerRoute(
    val animeId: String,
    val episodeId: String,
)

fun NavGraphBuilder.playerSection(
    onBack: () -> Unit,
) {
    composable<PlayerRoute> {
        PlayerScreen(onBack = onBack)
    }
}
