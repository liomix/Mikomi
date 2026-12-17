package com.liomix.mikomi.core.layout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.liomix.mikomi.core.designsystem.Theme

private const val HeaderKey = "grid-screen-header"

/**
 * 网格页骨架：海报墙、取景地、搜索结果都是这一种形状。
 *
 * 列数用 `GridCells` 而不是 `Int`：手机给 2 列、折叠屏和平板交给调用方给自适应，
 * 骨架本身不预设设备形态。
 *
 * [header] 占满整行（大图推荐位、分区标题），只给一个而不是暴露整个 `LazyGridScope` ——
 * 那个 DSL 不是 composable 上下文，暴露出去调用方也写不进去。
 * [itemContent] 只画单格，不碰排版。
 */
@Composable
fun <T> GridScreen(
    items: List<T>,
    itemContent: @Composable (item: T) -> Unit,
    modifier: Modifier = Modifier,
    topBar: (@Composable () -> Unit)? = null,
    gridCells: GridCells = GridCells.Fixed(2),
    contentPadding: PaddingValues = PaddingValues(
        start = Theme.spacing.lg,
        end = Theme.spacing.lg,
        top = Theme.spacing.sm,
        bottom = Theme.spacing.xxl,
    ),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(Theme.spacing.lg),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(Theme.spacing.md),
    key: ((item: T) -> Any)? = null,
    header: (@Composable () -> Unit)? = null,
) {
    BaseScreen(
        modifier = modifier,
        topBar = topBar,
        // 栅格自己带 contentPadding，外层不再加一遍，否则首尾会多出一倍留白
        contentPadding = PaddingValues(),
        verticalArrangement = Arrangement.Top,
        // 滚动与过度滚动（含拉伸）由 LazyVerticalGrid 自己承担，外层不再套同向滚动
        scrollable = false,
    ) {
        LazyVerticalGrid(
            columns = gridCells,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            verticalArrangement = verticalArrangement,
            horizontalArrangement = horizontalArrangement,
        ) {
            if (header != null) {
                item(key = HeaderKey, span = { GridItemSpan(maxLineSpan) }) { header() }
            }
            items(items = items, key = key) { item -> itemContent(item) }
        }
    }
}
