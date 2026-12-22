package com.liomix.mikomi.feature.detail.shared

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.liomix.mikomi.core.component.TabBar
import com.liomix.mikomi.core.component.TabBarState
import com.liomix.mikomi.core.component.TabBarStyle
import com.liomix.mikomi.core.component.rememberTabBarState

/** 详情页三个内容区的标签 */
internal enum class DetailTab(val label: String) {
    Overview("概览"),
    Credits("角色&主创"),
    Comments("评论"),
}

/**
 * 详情页标签栏：**下划线式**（[TabBarStyle.Underline]），不带胶囊、玻璃或卡片容器。
 *
 * 这栏是页面结构分隔（摘要 → 内容），不是浮在头图上的控件，所以用全宽三等分 +
 * 选中短下划线，避免在纯色页面底上再放一块孤立的玻璃胶囊；标签过高会让
 * 「角色&主创」三格挤在一起。
 *
 * 复用 [TabBar] 同一套选择语义（`selectableGroup` / `Role.Tab`）与指示器连续位置状态，
 * 以后内容区要加左右滑动切标签时，把同一个 [state] 传给 `Modifier.tabSwipe` 即可。
 *
 * @param selectedTab 当前选中的标签
 * @param onSelect 点击或拖动切换后回调
 * @param state 指示器位置状态，默认内部创建；内容区需要联动时由页面传入共享
 */
@Composable
internal fun DetailTabBar(
    selectedTab: DetailTab,
    onSelect: (DetailTab) -> Unit,
    modifier: Modifier = Modifier,
    state: TabBarState = rememberTabBarState(selectedTab.ordinal),
) {
    TabBar(
        tabs = DetailTab.entries.map { it.label },
        selectedIndex = selectedTab.ordinal,
        onSelect = { index -> onSelect(DetailTab.entries[index]) },
        style = TabBarStyle.Underline,
        state = state,
        modifier = modifier,
    )
}
