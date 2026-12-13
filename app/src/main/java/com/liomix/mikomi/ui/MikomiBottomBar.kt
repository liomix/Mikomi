package com.liomix.mikomi.ui

import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import com.liomix.mikomi.core.designsystem.icon.MikomiIcons
import com.liomix.mikomi.feature.home.HomeRoute
import com.liomix.mikomi.feature.map.MapRoute
import com.liomix.mikomi.feature.profile.ProfileRoute

/**
 * 一级页面的唯一来源：新增 Tab 只在这里加一行，导航图与底栏同时生效。
 */
enum class TopLevelDestination(
    val route: Any,
    val icon: ImageVector,
    val label: String,
) {
    Home(HomeRoute, MikomiIcons.Home, "首页"),
    Map(MapRoute, MikomiIcons.Map, "巡礼"),
    Profile(ProfileRoute, MikomiIcons.Profile, "我的"),
}

@Composable
fun MikomiBottomBar(
    navController: NavHostController,
    currentDestination: NavDestination?,
) {
    NavigationBar {
        TopLevelDestination.entries.forEach { destination ->
            val selected = currentDestination
                ?.hierarchy
                ?.any { it.hasRoute(destination.route::class) } == true

            NavigationBarItem(
                selected = selected,
                onClick = {
                    navController.navigate(destination.route) {
                        // 回到起始页再切 Tab，避免返回栈无限堆叠
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(destination.icon, contentDescription = destination.label) },
                label = { Text(destination.label) },
            )
        }
    }
}
