package com.liomix.mikomi.feature.profile

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object ProfileRoute

fun NavGraphBuilder.profileSection(
    onAnimeClick: (animeId: String) -> Unit,
    onOpenTheme: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    composable<ProfileRoute> {
        ProfileScreen(
            onAnimeClick = onAnimeClick,
            onOpenTheme = onOpenTheme,
            onOpenSettings = onOpenSettings,
        )
    }
}
