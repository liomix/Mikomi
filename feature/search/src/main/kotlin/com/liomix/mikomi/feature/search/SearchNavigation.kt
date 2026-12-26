package com.liomix.mikomi.feature.search

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.liomix.mikomi.core.componentpro.SharedFlightHost
import kotlinx.serialization.Serializable

/** 搜索页路由：独立于首页 / 详情，返回时由导航栈 pop 回来源页 */
@Serializable
data object SearchRoute

/**
 * 搜索 feature 的导航契约：只暴露路由类型与 section 扩展，
 * 组装层不需要认识 [SearchViewModel] 与页面内部结构。
 *
 * 顶栏搜索框与首页入口共用一个共享飞行 key，这一页也套上 [SharedFlightHost]，
 * 让首页 → 搜索页时胶囊从原位置展开飞入顶栏，返回时沿原路缩回。
 */
fun NavGraphBuilder.searchSection() {
    composable<SearchRoute> {
        SharedFlightHost(animatedVisibilityScope = this) {
            SearchScreen()
        }
    }
}
