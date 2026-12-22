package com.liomix.mikomi.feature.profile.shared

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Glass
import com.liomix.mikomi.core.component.TabBar
import com.liomix.mikomi.core.component.TabBarStyle
import com.liomix.mikomi.core.component.TabBarDefaults
import com.liomix.mikomi.core.component.TabBarState
import com.liomix.mikomi.core.component.tabSwipe
import com.liomix.mikomi.core.theme.GlassRole

/** 个人页的两条标签 */
internal val ProfileTabBarItems = listOf("历史", "收藏")

/** 个人页标签栏容器的圆角：外层玻璃与内部指示器共用，指示器才能同心内缩、四边等距 */
private val ProfileTabBarCornerRadius = 18.dp

/**
 * 个人页开启「左右滑动切标签」：内容区与标签栏共用 [state]，拖动时胶囊跟手、
 * 松手从指尖弹到落点。TabBar 侧默认关闭，这里显式开启。
 */
internal fun Modifier.profileTabSwipe(
    state: TabBarState,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
): Modifier = tabSwipe(
    state = state,
    selectedIndex = selectedIndex,
    tabCount = ProfileTabBarItems.size,
    onSelect = onSelect,
    enabled = true,
)

/**
 * 个人页标签栏：一条居中玻璃胶囊里放 [TabBar]。
 *
 * 尺寸照 Telegram 13.4.6 `SharedMediaLayout`：玻璃高 50dp、圆角 18dp，
 * 条目文字两侧各 16dp（[TabBarDefaults.IndicatorPadding]）。
 */
@Composable
internal fun ProfileTabBar(
    state: TabBarState,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = MaterialTheme.typography.titleSmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // 两格等宽；格宽取最长标签（文字宽 + 两侧内边距），再给两侧胶囊各留一圈 inset，
    // 否则最后一个标签的胶囊会被 TabBar 的边界夹偏
    val cellWidth = remember(style, density) {
        ProfileTabBarItems.maxOf { label ->
            with(density) {
                measurer.measure(label, style, maxLines = 1, softWrap = false).size.width.toDp()
            } + TabBarDefaults.IndicatorPadding * 2
        }
    }
    val barWidth = cellWidth * ProfileTabBarItems.size + TabBarDefaults.IndicatorInset * 4

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Glass(
            role = GlassRole.Overlay,
            shape = RoundedCornerShape(ProfileTabBarCornerRadius),
            border = false,
            modifier = Modifier.height(50.dp),
        ) {
            TabBar(
                tabs = ProfileTabBarItems,
                selectedIndex = selectedIndex,
                onSelect = onSelect,
                style = TabBarStyle.Pill,
                height = 50.dp,
                cornerRadius = ProfileTabBarCornerRadius,
                swipeEnabled = true,
                state = state,
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(barWidth),
            )
        }
    }
}
