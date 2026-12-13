package com.liomix.mikomi.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.liomix.mikomi.core.designsystem.MikomiTheme
import com.liomix.mikomi.core.layout.shell.BottomNavigationBar
import com.liomix.mikomi.feature.detail.DetailRoute
import com.liomix.mikomi.feature.detail.detailSection
import com.liomix.mikomi.feature.home.HomeRoute
import com.liomix.mikomi.feature.home.homeSection
import com.liomix.mikomi.feature.map.mapSection
import com.liomix.mikomi.feature.player.PlayerRoute
import com.liomix.mikomi.feature.player.playerSection
import com.liomix.mikomi.feature.profile.profileSection
import com.liomix.mikomi.feature.settings.SettingsRoute
import com.liomix.mikomi.feature.settings.ThemeRoute
import com.liomix.mikomi.feature.settings.settingsSection
import com.liomix.mikomi.feature.settings.themeSection

/**
 * App 组装层：只认识各 feature 的路由类型和 section 扩展，
 * 不认识它们的 ViewModel，也不认识它们的内部文件。
 */
@Composable
fun MikomiApp(appViewModel: AppViewModel = hiltViewModel()) {
    val settings by appViewModel.settings.collectAsStateWithLifecycle()

    MikomiTheme(themeMode = settings.themeMode, hue = settings.accentHue) {
        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = backStackEntry?.destination

        // 详情 / 播放 / 设置是二级页，不显示底栏
        val topLevelIndex = currentDestination.topLevelIndex()

        Scaffold(
            bottomBar = {
                if (topLevelIndex >= 0) {
                    BottomNavigationBar(
                        items = TopLevelDestination.items,
                        selectedIndex = topLevelIndex,
                        onSelect = { index ->
                            navController.navigate(TopLevelDestination.entries[index].route) {
                                // 回到起始页再切 Tab，避免返回栈无限堆叠
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
            },
            containerColor = MaterialTheme.colorScheme.background,
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = HomeRoute,
                modifier = Modifier.padding(innerPadding),
            ) {
                homeSection(
                    onAnimeClick = { animeId -> navController.navigate(DetailRoute(animeId)) },
                    onPlayEpisode = { animeId, episodeId ->
                        navController.navigate(PlayerRoute(animeId, episodeId))
                    },
                )
                mapSection(
                    onAnimeClick = { animeId -> navController.navigate(DetailRoute(animeId)) },
                )
                profileSection(
                    onAnimeClick = { animeId -> navController.navigate(DetailRoute(animeId)) },
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                )
                detailSection(
                    onBack = { navController.popBackStack() },
                    onPlayEpisode = { animeId, episodeId ->
                        navController.navigate(PlayerRoute(animeId, episodeId))
                    },
                )
                playerSection(onBack = { navController.popBackStack() })
                settingsSection(
                    onBack = { navController.popBackStack() },
                    onOpenTheme = { navController.navigate(ThemeRoute) },
                )
                themeSection(onBack = { navController.popBackStack() })
            }
        }
    }
}
