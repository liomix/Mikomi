package com.liomix.mikomi.feature.home.shared

import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.componentpro.AnimeCard
import com.liomix.mikomi.core.componentpro.AnimeCardSkeleton
import com.liomix.mikomi.core.model.Anime

object HomeAnimeSectionDefaults {
    /** 海报网格最小列宽：手机竖屏约 3 列，宽屏自动增加列数 */
    val MinCoverWidth = 100.dp

    /** 加载骨架卡片数量：铺满首屏并留一点滚动余量 */
    internal const val SkeletonCardCount = 12

    internal const val CoverContentType = "cover"

    internal const val SkeletonContentType = "cover-skeleton"
}

/**
 * 首页动漫区：网格里的海报墙条目，由 `HomeScreen` 编排进 `GridLayout`。
 *
 * 只是网格内容的一段，不承担页面职责（不拿 ViewModel / 不拿滚动状态 / 不管顶栏与留白）：
 * 给一组 [items] 就按 id 稳定复用，卡片是谁、单卡加载态怎么显示都交给 [AnimeCard]；
 * 入场装饰（如错峰淡入）由页面通过 [cardModifier] 按序号挂到卡片上。
 */
fun LazyGridScope.HomeAnimeSection(
    items: List<Anime>,
    onAnimeClick: (Anime) -> Unit,
    cardModifier: @Composable (index: Int) -> Modifier = { Modifier },
) {
    itemsIndexed(
        items = items,
        key = { _, anime -> anime.id },
        contentType = { _, _ -> HomeAnimeSectionDefaults.CoverContentType },
    ) { index, anime ->
        AnimeCard(
            anime = anime,
            onClick = { onAnimeClick(anime) },
            modifier = cardModifier(index),
        )
    }
}

/**
 * 首页动漫区「列表还没数据」时的加载态：只往当前网格里铺和成功态同列宽、同卡片比例的骨架条目。
 *
 * 加载只影响动漫区这一段：轮播与操作栏在 `HomeScreen` 里常驻，不会被整屏替换；
 * 骨架也直接复用页面的 `GridLayout`，列数、间距与成功态永远一致。
 * 列表有数据后，每个 [AnimeCard] 自己的封面加载态接管骨架。
 *
 * 扫光固定左右：海报墙横向排布，亮带跟着列表的排布方向走才不别扭
 * （上下扫光留给纵向条目组件）。
 */
fun LazyGridScope.HomeAnimeSectionSkeleton() {
    items(
        count = HomeAnimeSectionDefaults.SkeletonCardCount,
        contentType = { HomeAnimeSectionDefaults.SkeletonContentType },
    ) {
        AnimeCardSkeleton()
    }
}
