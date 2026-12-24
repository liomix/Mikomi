package com.liomix.mikomi.feature.detail.shared

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.liomix.mikomi.core.component.TabBarStyle
import com.liomix.mikomi.core.componentpro.TabPager

/** 详情页三个内容区的标签 */
internal enum class DetailTab(val label: String) {
    Overview("概览"),
    Credits("角色&主创"),
    Comments("评论"),
}

/**
 * 详情页标签页：把枚举绑到 [TabPager] —— 枚举顺序即页序、下划线样式。
 *
 * 左右滑切页、指示器液体跟手、松手吸附都由 [TabPager] 自带，页面只给当前选中项和内容；
 * 滑到还没加载过的标签时选中项变化，页面的懒加载照常触发。
 *
 * @param selectedTab 当前选中的标签
 * @param onSelect 点击标签、拖动落点或甩动切页后回调
 * @param modifier 整体修饰符
 * @param content 当前选中标签的内容
 */
@Composable
internal fun DetailTabBar(
    selectedTab: DetailTab,
    onSelect: (DetailTab) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    TabPager(
        tabs = DetailTab.entries.map { it.label },
        selectedIndex = selectedTab.ordinal,
        onSelect = { index -> onSelect(DetailTab.entries[index]) },
        modifier = modifier,
        style = TabBarStyle.Underline,
        content = content,
    )
}
