package com.liomix.mikomi.feature.home.shared

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Skeleton
import com.liomix.mikomi.core.component.SkeletonDirection
import com.liomix.mikomi.core.componentpro.AnimeCard
import com.liomix.mikomi.core.componentpro.AnimeCardDefaults
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.core.layout.GridLayout
import com.liomix.mikomi.core.model.Anime

object HomeAniSectionDefaults {
    /** 海报网格最小列宽：手机竖屏约 3 列，宽屏自动增加列数 */
    val MinPosterWidth = 100.dp

    /** 加载骨架卡片数量：铺满首屏并留一点滚动余量 */
    internal const val SkeletonCardCount = 12

    internal const val PosterContentType = "poster"
}

/**
 * 首页动漫区：网格里的海报墙条目，由 `HomeScreen` 编排进 `GridLayout`。
 *
 * 只是网格内容的一段，不承担页面职责（不拿 ViewModel / 不拿滚动状态 / 不管顶栏与留白）：
 * 给一组 [items] 就按 id 稳定复用，卡片是谁只交给 [AnimeCard]。
 */
fun LazyGridScope.HomeAniSection(
    items: List<Anime>,
    onAnimeClick: (String) -> Unit,
) {
    items(
        items = items,
        key = { it.id },
        contentType = { HomeAniSectionDefaults.PosterContentType },
    ) { anime ->
        AnimeCard(
            anime = anime,
            onClick = { onAnimeClick(anime.id) },
        )
    }
}

/**
 * 首页动漫区加载态：铺一层和成功态同列宽、同卡片比例的骨架。
 *
 * 扫光固定左右：海报墙横向排布，亮带跟着列表的排布方向走才不别扭
 * （上下扫光留给纵向条目组件）。
 *
 * @param contentPadding 网格内边距，由页面决定（顶部要避开浮层顶栏）
 */
@Composable
fun HomeAniSectionSkeleton(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    GridLayout(
        columns = GridCells.Adaptive(HomeAniSectionDefaults.MinPosterWidth),
        modifier = modifier,
        contentPadding = contentPadding,
    ) {
        items(HomeAniSectionDefaults.SkeletonCardCount) {
            SkeletonCard()
        }
    }
}

/** 海报卡片的骨架占位：同比例的封面块 + 一条标题占位 */
@Composable
private fun SkeletonCard(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Skeleton(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(AnimeCardDefaults.CoverAspectRatio),
            direction = SkeletonDirection.Horizontal,
            shape = MaterialTheme.shapes.medium,
        )
        Spacer(Modifier.height(Theme.spacing.xs))
        Skeleton(
            modifier = Modifier
                .fillMaxWidth(0.7f)
                .height(Theme.spacing.md),
            direction = SkeletonDirection.Horizontal,
            shape = MaterialTheme.shapes.extraSmall,
        )
    }
}
