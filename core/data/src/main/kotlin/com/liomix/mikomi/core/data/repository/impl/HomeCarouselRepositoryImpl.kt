package com.liomix.mikomi.core.data.repository.impl

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.data.repository.HomeCarouselRepository
import com.liomix.mikomi.core.data.source.bangumi.BangumiSource
import com.liomix.mikomi.core.model.Anime
import javax.inject.Inject

/**
 * 首页轮播仓库实现：目前直接转给 [BangumiSource] 的轮播取数方法。
 *
 * 之后要给轮播加缓存、预取或别的数据源时，策略加在这一层；动漫区仓库不受影响。
 */
class HomeCarouselRepositoryImpl @Inject constructor(
    private val bangumiSource: BangumiSource,
) : HomeCarouselRepository {

    override suspend fun getHomeCarousel(): DataResult<List<Anime>> = bangumiSource.getHomeCarousel()
}
