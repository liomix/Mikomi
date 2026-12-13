package com.liomix.mikomi.core.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.liomix.mikomi.core.designsystem.MikomiTheme

/**
 * 页面骨架：底色 + 顶栏槽位 + 内容区，三件事只在这里做一次。
 *
 * 顶栏走槽位而不是塞一个 TopBar 参数，是为了让这个骨架不依赖 shell 层：
 * 没有顶栏、换成搜索栏、换成吸顶大标题，都只是少传或多传一个 composable。
 *
 * [contentPadding] 与 `Container` 同一个契约：**它给了，内容就别再加**。
 * 页面级横向留白改这里；内容块自己要贴边（通栏列表、出血图）时把它清成 `PaddingValues()`，
 * 由各块自己决定缩进 —— 两层各加一次 16 就会得到 32，且看不出是哪边多给的。
 */
@Composable
fun BaseScreen(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(horizontal = MikomiTheme.spacing.lg),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(MikomiTheme.spacing.md),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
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
