package com.liomix.mikomi.core.componentpro.motion

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * SearchBox 搜索框族：跨页同一个控件的外壳共享（首页搜索入口 ⇄ 搜索页 / 搜索结果顶栏搜索框）。
 *
 * 与条目级三族不同，它共享的是**页面级恒定控件** —— 两端都是 40dp 高圆形胶囊，外壳随边界变形，
 * 两端内部是两套控件（提示文字 / 输入框），内容在边界末段淡换；key 为固定常量，不随内容变化。
 * 节奏走族规则：[rememberSharedElementBoundsTransform] + [rememberSharedContentSwap]。
 */
@Composable
fun Modifier.sharedSearchBoxElement(): Modifier {
    val (enter, exit) = rememberSharedContentSwap()
    return sharedBoundsNode(
        key = SharedKeys.searchBox,
        shape = CircleShape,
        boundsTransform = rememberSharedElementBoundsTransform(),
        enter = enter,
        exit = exit,
    )
}
