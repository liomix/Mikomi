package com.liomix.mikomi.feature.search

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.liomix.mikomi.core.componentpro.SharedFlightHost
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.feature.search.result.SearchResultScreen
import kotlinx.serialization.Serializable

/** 搜索页路由：独立于首页 / 详情，返回时由导航栈 pop 回来源页 */
@Serializable
data object SearchRoute

/** 搜索结果页路由：搜索页的二级页面，带着检索词打开 */
@Serializable
data class SearchResultRoute(val query: String)

/**
 * 搜索 feature 的导航契约：只暴露路由类型与 section 扩展，
 * 组装层不需要认识两个页面的 ViewModel 与内部结构。
 *
 * - [SearchRoute] 顶栏搜索框与首页入口共用共享飞行 key，套上 [SharedFlightHost]，
 *   首页 → 搜索页时胶囊从原位置展开飞入顶栏，返回时沿原路缩回；
 * - [SearchResultRoute] 是挂在搜索页之上的二级页：不参与搜索胶囊飞行，
 *   返回由页面顶栏 / 系统返回触发导航 pop。
 */
fun NavGraphBuilder.searchSection(
    onOpenResult: (query: String) -> Unit,
    onBack: () -> Unit,
    onAnimeClick: (Anime) -> Unit,
) {
    composable<SearchRoute> {
        SharedFlightHost(animatedVisibilityScope = this) {
            SearchScreen(onSearch = onOpenResult)
        }
    }
    composable<SearchResultRoute> { entry ->
        val route = entry.toRoute<SearchResultRoute>()
        SearchResultScreen(
            query = route.query,
            onBack = onBack,
            onSearch = onOpenResult,
            onAnimeClick = onAnimeClick,
        )
    }
}
