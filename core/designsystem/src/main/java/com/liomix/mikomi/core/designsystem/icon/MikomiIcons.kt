package com.liomix.mikomi.core.designsystem.icon

import androidx.compose.ui.graphics.vector.ImageVector
import io.github.lyxnx.compose.ui.tablericons.TablerIcons
import io.github.lyxnx.compose.ui.tablericons.outline.ChevronLeft
import io.github.lyxnx.compose.ui.tablericons.outline.ChevronRight
import io.github.lyxnx.compose.ui.tablericons.outline.CirclePlay
import io.github.lyxnx.compose.ui.tablericons.outline.Heart
import io.github.lyxnx.compose.ui.tablericons.outline.Home
import io.github.lyxnx.compose.ui.tablericons.outline.InfoCircle
import io.github.lyxnx.compose.ui.tablericons.outline.Map2
import io.github.lyxnx.compose.ui.tablericons.outline.MapPin
import io.github.lyxnx.compose.ui.tablericons.outline.Palette
import io.github.lyxnx.compose.ui.tablericons.outline.PlayerPlay
import io.github.lyxnx.compose.ui.tablericons.outline.Route
import io.github.lyxnx.compose.ui.tablericons.outline.Settings
import io.github.lyxnx.compose.ui.tablericons.outline.Sparkles
import io.github.lyxnx.compose.ui.tablericons.outline.Star
import io.github.lyxnx.compose.ui.tablericons.outline.User
import io.github.lyxnx.compose.ui.tablericons.outline.Wifi

/**
 * 图标只有一个出口：换图标库时改这里，而不是改十几处 UI 文件。
 */
object MikomiIcons {
    val Home: ImageVector = TablerIcons.Outline.Home
    val Map: ImageVector = TablerIcons.Outline.Map2
    val MapPin: ImageVector = TablerIcons.Outline.MapPin
    val Route: ImageVector = TablerIcons.Outline.Route
    val Profile: ImageVector = TablerIcons.Outline.User
    val Settings: ImageVector = TablerIcons.Outline.Settings
    val Favorite: ImageVector = TablerIcons.Outline.Heart
    val Play: ImageVector = TablerIcons.Outline.PlayerPlay
    val Episode: ImageVector = TablerIcons.Outline.CirclePlay
    val Trending: ImageVector = TablerIcons.Outline.Sparkles
    val Rating: ImageVector = TablerIcons.Outline.Star
    val Palette: ImageVector = TablerIcons.Outline.Palette
    val Network: ImageVector = TablerIcons.Outline.Wifi
    val About: ImageVector = TablerIcons.Outline.InfoCircle
    val Back: ImageVector = TablerIcons.Outline.ChevronLeft
    val Forward: ImageVector = TablerIcons.Outline.ChevronRight
}
