package com.liomix.mikomi.feature.profile

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.liomix.mikomi.core.model.WatchHistory
import com.liomix.mikomi.feature.profile.history.ProfileHistoryScreen
import kotlinx.serialization.Serializable

@Serializable
data object ProfileRoute

/** 个人页的二级页：完整观看历史（多选 / 全选删除）。 */
@Serializable
data object ProfileHistoryRoute

fun NavGraphBuilder.profileSection(
    onHistoryClick: (WatchHistory) -> Unit,
    onOpenHistory: () -> Unit,
    onBackFromHistory: () -> Unit,
    onOpenTheme: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    composable<ProfileRoute> {
        ProfileScreen(
            onHistoryClick = onHistoryClick,
            onOpenTheme = onOpenTheme,
            onOpenSettings = onOpenSettings,
            onOpenHistory = onOpenHistory,
        )
    }
    composable<ProfileHistoryRoute> {
        ProfileHistoryScreen(
            onBack = onBackFromHistory,
            onHistoryClick = onHistoryClick,
        )
    }
}
