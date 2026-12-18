package com.liomix.mikomi.core.data.repository.impl

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.map
import com.liomix.mikomi.core.data.repository.HomeCarouselRepository
import com.liomix.mikomi.core.data.source.mikomi.MikomiSource
import com.liomix.mikomi.core.model.Carousel
import javax.inject.Inject

/**
 * 首页轮播仓库实现：轮播的唯一来源是 [MikomiSource]（自家的 GitHub Pages 静态 JSON），
 * 不再从 Bangumi 取数、也没有任何回退；策略（过滤半截条目、按 sort 排序、按 id 去重）在这一层收口。
 *
 * 以后接自己的后端时：新增对应 Source 换掉构造注入，或在这一层做缓存/兜底；
 * 接口 [HomeCarouselRepository] 与页面完全不感知来源变化。
 */
class HomeCarouselRepositoryImpl @Inject constructor(
    private val mikomiSource: MikomiSource,
) : HomeCarouselRepository {

    override suspend fun getHomeCarousel(): DataResult<List<Carousel>> =
        mikomiSource.getHomeCarousels().map { list ->
            list
                .filter { it.id.isNotBlank() && it.animeId.isNotBlank() && it.imageUrl.isNotBlank() }
                // 排序权重小的在前，同权按 id 稳定兜底
                .sortedWith(compareBy<Carousel>({ it.sort }, { it.id }))
                .distinctBy { it.id }
        }
}
