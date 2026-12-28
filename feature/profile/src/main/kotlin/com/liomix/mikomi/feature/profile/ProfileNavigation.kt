package com.liomix.mikomi.feature.profile

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.liomix.mikomi.core.model.WatchHistory
import kotlinx.serialization.Serializable

@Serializable
data object ProfileRoute

fun NavGraphBuilder.profileSection(
    onHistoryClick: (WatchHistory) -> Unit,
    onOpenTheme: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    composable<ProfileRoute> {
        ProfileScreen(
            onHistoryClick = onHistoryClick,
            onOpenTheme = onOpenTheme,
            onOpenSettings = onOpenSettings,
        )
    }
}
