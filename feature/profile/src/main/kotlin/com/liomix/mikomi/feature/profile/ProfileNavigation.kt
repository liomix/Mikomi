package com.liomix.mikomi.feature.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.liomix.mikomi.core.componentpro.motion.SharedElementHost
import com.liomix.mikomi.core.model.AnimePreview
import com.liomix.mikomi.core.model.WatchHistory
import com.liomix.mikomi.feature.profile.collect.ProfileCollectScreen
import com.liomix.mikomi.feature.profile.history.ProfileHistoryScreen
import kotlinx.serialization.Serializable

/** 个人页分组的导航图：根页与其二级页共用一个 ViewModel，收藏列表首帧即就绪 */
@Serializable
data object ProfileGraph

@Serializable
data object ProfileRoute

/** 个人页的二级页：完整观看历史（多选 / 全选删除）。 */
@Serializable
data object ProfileHistoryRoute

/** 个人页的二级页：完整收藏（多选 / 全选取消收藏）。 */
@Serializable
data object ProfileCollectRoute

fun NavGraphBuilder.profileSection(
    navController: NavController,
    onHistoryClick: (WatchHistory) -> Unit,
    onCollectClick: (AnimePreview) -> Unit,
    onOpenHistory: () -> Unit,
    onBackFromHistory: () -> Unit,
    onOpenCollections: () -> Unit,
    onBackFromCollections: () -> Unit,
    onOpenTheme: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    navigation<ProfileGraph>(startDestination = ProfileRoute) {
        // 根页与二级页共用同一份 ProfileViewModel：数据不重新订阅、首帧就有列表，
        // 共享元素转场开始时目标卡片已经就位
        composable<ProfileRoute> {
            SharedElementHost(animatedVisibilityScope = this, renderInPlace = true) {
                ProfileScreen(
                    onHistoryClick = onHistoryClick,
                    onCollectClick = onCollectClick,
                    onOpenTheme = onOpenTheme,
                    onOpenSettings = onOpenSettings,
                    onOpenHistory = onOpenHistory,
                    onOpenCollections = onOpenCollections,
                    viewModel = profileViewModel(navController),
                )
            }
        }
        composable<ProfileHistoryRoute> {
            ProfileHistoryScreen(
                onBack = onBackFromHistory,
                onHistoryClick = onHistoryClick,
                viewModel = profileViewModel(navController),
            )
        }
        composable<ProfileCollectRoute> {
            SharedElementHost(animatedVisibilityScope = this, renderInPlace = true) {
                ProfileCollectScreen(
                    onBack = onBackFromCollections,
                    onCollectClick = onCollectClick,
                    viewModel = profileViewModel(navController),
                )
            }
        }
    }
}

@Composable
private fun profileViewModel(navController: NavController): ProfileViewModel {
    val graphEntry: NavBackStackEntry = remember(navController) {
        navController.getBackStackEntry<ProfileGraph>()
    }
    return hiltViewModel(graphEntry)
}
