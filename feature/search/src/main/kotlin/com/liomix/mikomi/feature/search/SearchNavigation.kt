package com.liomix.mikomi.feature.search

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.liomix.mikomi.core.componentpro.motion.SharedElementHost
import com.liomix.mikomi.core.model.AnimePreview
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
 * - [SearchRoute] 顶栏搜索框与首页入口共用共享元素转场 key，套上 [SharedElementHost]，
 *   首页 → 搜索页时胶囊从原位置展开进入顶栏，返回时沿原路缩回；
 * - [SearchResultRoute] 是挂在搜索页之上的二级页：不参与搜索胶囊共享元素转场，但结果卡片要共享转入详情，
 *   同样套 [SharedElementHost] 才拿得到本页的共享元素转场作用域；
 *   返回（顶栏返回按钮或系统返回）统一 pop 回 [SearchRoute]，搜索页在离场时已收起草稿，
 *   回到的是初始态（空输入 + 搜索历史），不是刚提交词的搜索建议；
 * - 搜索页出现建议时，系统返回先由页面接管（清输入回历史区），通过 [onBackTakenChange] 让宿主让开。
 */
fun NavGraphBuilder.searchSection(
    onOpenResult: (query: String) -> Unit,
    onBack: () -> Unit,
    onAnimeClick: (AnimePreview) -> Unit,
    onBackTakenChange: (Boolean) -> Unit = {},
) {
    composable<SearchRoute> {
        SharedElementHost(animatedVisibilityScope = this) {
            SearchScreen(
                onSearch = onOpenResult,
                onAnimeClick = onAnimeClick,
                onBackTakenChange = onBackTakenChange,
            )
        }
    }
    composable<SearchResultRoute> { entry ->
        val route = entry.toRoute<SearchResultRoute>()
        SharedElementHost(animatedVisibilityScope = this) {
            SearchResultScreen(
                query = route.query,
                onBack = onBack,
                onSearch = onOpenResult,
                onAnimeClick = onAnimeClick,
            )
        }
    }
}
