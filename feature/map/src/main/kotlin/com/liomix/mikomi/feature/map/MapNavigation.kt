package com.liomix.mikomi.feature.map

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object MapRoute

/**
 * 巡礼页要沉浸（把底栏藏掉），但底栏归宿主管，所以把状态变化当回调传出去 ——
 * 组件不认识宿主，宿主决定第一时间怎么响应。
 */
fun NavGraphBuilder.mapSection(
    onAnimeClick: (animeId: String) -> Unit,
    onImmersiveChange: (Boolean) -> Unit = {},
) {
    composable<MapRoute> {
        MapScreen(
            onAnimeClick = onAnimeClick,
            onImmersiveChange = onImmersiveChange,
        )
    }
}
