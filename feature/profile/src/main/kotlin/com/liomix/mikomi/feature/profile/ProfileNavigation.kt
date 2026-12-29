package com.liomix.mikomi.feature.profile

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.liomix.mikomi.core.componentpro.SharedElementHost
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
    // 个人页收藏区 / 收藏完整页的海报进详情时与详情封面共享元素转场：
    // 两个页面都要包 SharedElementHost 才拿得到本页的共享元素作用域；
    // 卡片留在各自网格层内形变（renderInPlace），由带头部条的卡片容器裁剪，
    // 从收藏完整页返回时封面不会浮到 Content 卡片头部上方再归位。
    composable<ProfileRoute> {
        SharedElementHost(animatedVisibilityScope = this, renderInPlace = true) {
            ProfileScreen(
                onHistoryClick = onHistoryClick,
                onCollectClick = onCollectClick,
                onOpenTheme = onOpenTheme,
                onOpenSettings = onOpenSettings,
                onOpenHistory = onOpenHistory,
                onOpenCollections = onOpenCollections,
            )
        }
    }
    composable<ProfileHistoryRoute> {
        ProfileHistoryScreen(
            onBack = onBackFromHistory,
            onHistoryClick = onHistoryClick,
        )
    }
    composable<ProfileCollectRoute> {
        SharedElementHost(animatedVisibilityScope = this, renderInPlace = true) {
            ProfileCollectScreen(
                onBack = onBackFromCollections,
                onCollectClick = onCollectClick,
            )
        }
    }
}
