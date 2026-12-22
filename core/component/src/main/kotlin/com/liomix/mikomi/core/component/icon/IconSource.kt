package com.liomix.mikomi.core.component.icon

import androidx.compose.ui.graphics.vector.ImageVector
import io.github.lyxnx.compose.ui.tablericons.TablerIcons
import io.github.lyxnx.compose.ui.tablericons.outline.Calendar
import io.github.lyxnx.compose.ui.tablericons.outline.BlendMode
import io.github.lyxnx.compose.ui.tablericons.outline.CarouselHorizontal
import io.github.lyxnx.compose.ui.tablericons.outline.Category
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
import io.github.lyxnx.compose.ui.tablericons.outline.Search
import io.github.lyxnx.compose.ui.tablericons.outline.Settings
import io.github.lyxnx.compose.ui.tablericons.outline.Sparkles
import io.github.lyxnx.compose.ui.tablericons.outline.Star
import io.github.lyxnx.compose.ui.tablericons.outline.TransitionRight
import io.github.lyxnx.compose.ui.tablericons.outline.Trophy
import io.github.lyxnx.compose.ui.tablericons.outline.User
import io.github.lyxnx.compose.ui.tablericons.outline.Wifi
import io.github.lyxnx.compose.ui.tablericons.outline.X

/**
 * 图标只有一个出口。换图标库只改这个文件，不动任何页面。
 *
 * 命名按「语义」而不是「形状」：`Back` 而不是 `ChevronLeft` ——
 * 换库时形状会变，语义不会。
 *
 * `by lazy` 保证 ImageVector 只构造一次；这个库的属性本身有缓存，
 * 但把这件事写死在我们的代码里，换库时不用重新确认。
 */
object IconSource {
    val Home: ImageVector by lazy { TablerIcons.Outline.Home }
    val Map: ImageVector by lazy { TablerIcons.Outline.Map2 }
    val MapPin: ImageVector by lazy { TablerIcons.Outline.MapPin }
    val Route: ImageVector by lazy { TablerIcons.Outline.Route }
    val Profile: ImageVector by lazy { TablerIcons.Outline.User }
    val Settings: ImageVector by lazy { TablerIcons.Outline.Settings }
    val Favorite: ImageVector by lazy { TablerIcons.Outline.Heart }
    val Play: ImageVector by lazy { TablerIcons.Outline.PlayerPlay }
    val Episode: ImageVector by lazy { TablerIcons.Outline.CirclePlay }
    val Trending: ImageVector by lazy { TablerIcons.Outline.Sparkles }
    val Schedule: ImageVector by lazy { TablerIcons.Outline.Calendar }
    val Rank: ImageVector by lazy { TablerIcons.Outline.Trophy }
    val Category: ImageVector by lazy { TablerIcons.Outline.Category }
    val Rating: ImageVector by lazy { TablerIcons.Outline.Star }
    val Palette: ImageVector by lazy { TablerIcons.Outline.Palette }
    val Carousel: ImageVector by lazy { TablerIcons.Outline.CarouselHorizontal }
    val Network: ImageVector by lazy { TablerIcons.Outline.Wifi }
    val About: ImageVector by lazy { TablerIcons.Outline.InfoCircle }
    val Back: ImageVector by lazy { TablerIcons.Outline.ChevronLeft }
    val Forward: ImageVector by lazy { TablerIcons.Outline.ChevronRight }
    val Search: ImageVector by lazy { TablerIcons.Outline.Search }
    val Close: ImageVector by lazy { TablerIcons.Outline.X }
    val Fade: ImageVector by lazy { TablerIcons.Outline.BlendMode }
    val Slide: ImageVector by lazy { TablerIcons.Outline.TransitionRight }
}
