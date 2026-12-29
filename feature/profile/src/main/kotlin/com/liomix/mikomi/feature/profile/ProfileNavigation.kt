package com.liomix.mikomi.feature.profile

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.liomix.mikomi.core.model.AnimePreview
import com.liomix.mikomi.core.model.WatchHistory
import com.liomix.mikomi.feature.profile.collect.ProfileCollectScreen
import com.liomix.mikomi.feature.profile.history.ProfileHistoryScreen
import kotlinx.serialization.Serializable

@Serializable
data object ProfileRoute

/** 个人页的二级页：完整观看历史（多选 / 全选删除）。 */
@Serializable
data object ProfileHistoryRoute

/** 个人页的二级页：完整收藏（多选 / 全选取消收藏）。 */
@Serializable
data object ProfileCollectRoute

fun NavGraphBuilder.profileSection(
    onHistoryClick: (WatchHistory) -> Unit,
    onCollectClick: (AnimePreview) -> Unit,
    onOpenHistory: () -> Unit,
    onBackFromHistory: () -> Unit,
    onOpenCollections: () -> Unit,
    onBackFromCollections: () -> Unit,
    onOpenTheme: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    composable<ProfileRoute> {
        ProfileScreen(
            onHistoryClick = onHistoryClick,
            onCollectClick = onCollectClick,
            onOpenTheme = onOpenTheme,
            onOpenSettings = onOpenSettings,
            onOpenHistory = onOpenHistory,
            onOpenCollections = onOpenCollections,
        )
    }
    composable<ProfileHistoryRoute> {
        ProfileHistoryScreen(
            onBack = onBackFromHistory,
            onHistoryClick = onHistoryClick,
        )
    }
    composable<ProfileCollectRoute> {
        ProfileCollectScreen(
            onBack = onBackFromCollections,
            onCollectClick = onCollectClick,
        )
    }
}
