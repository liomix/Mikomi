package com.liomix.mikomi.core.data.repository.impl

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.data.repository.HomeAniSectionRepository
import com.liomix.mikomi.core.data.source.bangumi.BangumiSource
import com.liomix.mikomi.core.model.Anime
import javax.inject.Inject

/**
 * 首页动漫区仓库实现：目前直接转给 [BangumiSource]。
 *
 * 缓存、去重、合并多数据源等策略在接 Room 后加在这一层；数据源本身只负责取数与映射。
 */
class HomeAniSectionRepositoryImpl @Inject constructor(
    private val bangumiSource: BangumiSource,
) : HomeAniSectionRepository {

    override suspend fun getHomeAnime(): DataResult<List<Anime>> = bangumiSource.getHomeAnime()
}
