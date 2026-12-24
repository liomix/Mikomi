package com.liomix.mikomi.feature.profile.shared

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.TabBarDefaults
import com.liomix.mikomi.core.component.TabBarStyle
import com.liomix.mikomi.core.componentpro.TabPager
import com.liomix.mikomi.core.theme.Theme

/** 个人页的两条标签 */
private val ProfileTabBarItems = listOf("历史", "收藏")

/** 个人页标签栏规格：高 50dp、圆角 18dp（照 Telegram 13.4.6 `SharedMediaLayout`） */
private val ProfileTabBarHeight = 50.dp
private val ProfileTabBarCornerRadius = 18.dp

/**
 * 个人页标签栏：把两条标签、胶囊样式与居中定宽布局绑到 [TabPager] 上。
 *
 * 页面只声明选中项、切换回调与内容；左右滑切页、指示器跟手、松手吸附都由 [TabPager] 承担。
 * 栏宽按最长标签文字 + 两侧内边距（[TabBarDefaults.IndicatorPadding]）算，两侧再各留一圈 inset，
 * 作为 [TabPager] 的 `width` 传入；外层容器只负责居中与上下留白。
 */
@Composable
internal fun ProfileTabBar(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    TabPager(
        tabs = ProfileTabBarItems,
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        modifier = modifier,
        style = TabBarStyle.Pill,
        height = ProfileTabBarHeight,
        width = rememberProfileTabBarWidth(),
        cornerRadius = ProfileTabBarCornerRadius,
        contentModifier = contentModifier,
        barContainer = { bar -> ProfileTabBarContainer(bar) },
        content = content,
    )
}

/** 栏宽 = 最长标签的胶囊宽 × 标签数 + 两侧各一圈内缩（与 [TabBarDefaults] 同一份几何） */
@Composable
private fun rememberProfileTabBarWidth(): Dp {
    val style = MaterialTheme.typography.titleSmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(style, density) {
        val cellWidth = ProfileTabBarItems.maxOf { label ->
            with(density) {
                measurer.measure(label, style, maxLines = 1, softWrap = false).size.width.toDp()
            } + TabBarDefaults.IndicatorPadding * 2
        }
        cellWidth * ProfileTabBarItems.size + TabBarDefaults.IndicatorInset * 4
    }
}

/** 个人页标签栏的外层留白与居中：只包栏、不包内容 */
@Composable
private fun ProfileTabBarContainer(bar: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .padding(bottom = Theme.spacing.md),
        contentAlignment = Alignment.Center,
    ) {
        bar()
    }
}
