package com.liomix.mikomi.core.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.liomix.mikomi.core.designsystem.Theme

/**
 * 页面骨架：底色 + 顶栏槽位 + 内容区，三件事只在这里做一次。
 *
 * 顶栏走槽位而不是塞一个 TopBar 参数，是为了让这个骨架不依赖 shell 层：
 * 没有顶栏、换成搜索栏、换成吸顶大标题，都只是少传或多传一个 composable。
 *
 * **状态栏/刘海/手势条由这里统一避让**（`WindowInsets.safeDrawing`）。宿主不再替页面让位 ——
 * 宿主一旦统一 inset，就再没有「整屏页」了：地图那种要把画面铺到状态栏底下的页面，
 * 拿到的永远是已经缩过一圈的区域。所以规矩是：**底色画到 0，内容各页自己避**。
 * 要整屏的页面（地图、播放）不用这个骨架，自己决定。
 *
 * [contentPadding] 与 `Container` 同一个契约：**它给了，内容就别再加**。
 * 页面级横向留白改这里；内容块自己要贴边（通栏列表、出血图）时把它清成 `PaddingValues()`，
 * 由各块自己决定缩进 —— 两层各加一次 16 就会得到 32，且看不出是哪边多给的。
 */
@Composable
fun BaseScreen(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(horizontal = Theme.spacing.lg),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(Theme.spacing.md),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        topBar()

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(contentPadding),
            verticalArrangement = verticalArrangement,
            content = content,
        )
    }
}
