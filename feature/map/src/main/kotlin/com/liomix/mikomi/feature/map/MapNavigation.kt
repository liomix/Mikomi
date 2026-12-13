package com.liomix.mikomi.feature.map

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object MapRoute

/**
 * 巡礼页要沉浸（把底栏藏掉），但底栏归宿主管，所以三件事分开：
 *
 * - [onImmersiveChange]：页面**申请**沉浸 —— 进页两秒后地图铺满，跟「现在有没有显示」无关；
 * - [barVisible]：宿主**告诉**页面底栏此刻看得见吗 —— 页面据此决定要不要摆那条唤出指示器；
 * - [onRevealBar]：页面**请求**把底栏叫出来 —— 指示器点一下走这里。
 *
 * 显隐状态只存在宿主一处，因为返回键也要能叫回底栏；页面自己留一份就会有两套真相。
 *
 * [onBackTakenChange]：页面**宣布**这一下返回归它（比如搜索开着，该先收起搜索）。
 * 宿主的处理器排在导航库之后才轮得到，所以必须由页面告诉它什么时候让开。
 */
fun NavGraphBuilder.mapSection(
    onAnimeClick: (animeId: String) -> Unit,
    onImmersiveChange: (Boolean) -> Unit = {},
    barVisible: Boolean = true,
    onRevealBar: () -> Unit = {},
    onBackTakenChange: (Boolean) -> Unit = {},
) {
    composable<MapRoute> {
        MapScreen(
            onAnimeClick = onAnimeClick,
            onImmersiveChange = onImmersiveChange,
            barVisible = barVisible,
            onRevealBar = onRevealBar,
            onBackTakenChange = onBackTakenChange,
        )
    }
}
