package com.liomix.mikomi.core.layout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.liomix.mikomi.core.designsystem.Theme

/**
 * 网格布局：只管「网格怎么排」—— 列数、间距、内边距、滚动状态，以及把 [content] 交给
 * `LazyGridScope` 由调用方自己编排（整行头部、分组、条目）。
 *
 * 不含页面外框：底色、顶栏、状态栏/底栏留白都由页面决定（首页这类整屏页，网格从 y = 0
 * 铺到屏幕顶端，`contentPadding` 直接当内容边距用）。整行头部用 `span = { GridItemSpan(maxLineSpan) }`
 * 在调用方写，布局本身不预设有没有头部、头部有几段。
 *
 * @param columns 列定义，如 `GridCells.Adaptive(100.dp)` / `GridCells.Fixed(2)`
 * @param state 列表状态，页面要按滚动驱动顶栏/折叠时传入自己的状态
 * @param contentPadding 网格内边距
 * @param content 网格内容：`item` / `items` 的编排属于调用方，这里只给布局与默认间距
 */
@Composable
fun GridLayout(
    columns: GridCells,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    contentPadding: PaddingValues = PaddingValues(),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(Theme.spacing.md),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(Theme.spacing.md),
    content: LazyGridScope.() -> Unit,
) {
    LazyVerticalGrid(
        columns = columns,
        modifier = modifier,
        state = state,
        contentPadding = contentPadding,
        horizontalArrangement = horizontalArrangement,
        verticalArrangement = verticalArrangement,
        content = content,
    )
}
