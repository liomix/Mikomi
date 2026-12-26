package com.liomix.mikomi.feature.search

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** 搜索页路由：独立于首页 / 详情，返回时由导航栈 pop 回来源页 */
@Serializable
data object SearchRoute

/**
 * 搜索 feature 的导航契约：只暴露路由类型与 section 扩展，
 * 组装层不需要认识 [SearchViewModel] 与页面内部结构。
 */
fun NavGraphBuilder.searchSection(
    onBack: () -> Unit,
) {
    composable<SearchRoute> {
        SearchScreen(onBack = onBack)
    }
}
