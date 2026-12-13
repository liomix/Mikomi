package com.liomix.mikomi.ui

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.layout.shell.BottomNavigationItem
import com.liomix.mikomi.feature.home.HomeRoute
import com.liomix.mikomi.feature.map.MapRoute
import com.liomix.mikomi.feature.profile.ProfileRoute

/**
 * 一级页面的唯一来源：新增 Tab 只在这里加一行，导航图与底栏同时生效。
 *
 * 路由留在这层：底栏组件只认「图标 + 文字」，跳到哪里是 app 的事。
 */
enum class TopLevelDestination(
    val route: Any,
    val icon: ImageVector,
    val label: String,
) {
    Home(HomeRoute, IconSource.Home, "首页"),
    Map(MapRoute, IconSource.Map, "巡礼"),
    Profile(ProfileRoute, IconSource.Profile, "我的"),
    ;

    companion object {
        val items: List<BottomNavigationItem> = entries.map {
            BottomNavigationItem(icon = it.icon, label = it.label)
        }
    }
}

/**
 * 当前返回栈落在哪个一级页。不在任何一级页时返回 -1，
 * 调用方据此决定要不要显示底栏 —— 不给「显示但全灰」这种中间态。
 */
fun NavDestination?.topLevelIndex(): Int = TopLevelDestination.entries.indexOfFirst { destination ->
    this?.hierarchy?.any { it.hasRoute(destination.route::class) } == true
}
