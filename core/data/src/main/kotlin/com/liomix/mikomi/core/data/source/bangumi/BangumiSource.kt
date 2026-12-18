package com.liomix.mikomi.core.data.source.bangumi

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.map
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.network.bangumi.client.BangumiApi
import com.liomix.mikomi.core.network.safeApiCall
import javax.inject.Inject

/**
 * Bangumi 数据源的统一出口：只认 [BangumiApi]，对外一律吐 `core:model` 的领域模型。
 *
 * 错误在本层被 [safeApiCall] 翻成 [DataResult]，DTO 与 Retrofit 类型不外泄；
 * 仓库只做策略（缓存、合并、兜底），不再碰网络调用与字段映射。
 */
class BangumiSource @Inject constructor(
    private val api: BangumiApi,
) {

    /**
     * 首页动漫区：取 Bangumi 动画条目按排名居前的列表。
     *
     * `type = 2` 是动画；`sort = "rank"` 按排名由高到低。
     */
    suspend fun getHomeAnime(limit: Int = HOME_ANIME_LIMIT): DataResult<List<Anime>> =
        safeApiCall {
            api.getSubjects(
                type = SUBJECT_TYPE_ANIME,
                sort = SUBJECT_SORT_RANK,
                limit = limit,
            )
        }.map { page -> page.data.map { it.toAnime() } }

    private companion object {
        const val SUBJECT_TYPE_ANIME = 2
        const val SUBJECT_SORT_RANK = "rank"

        /** 首页海报墙一屏约 8 行、3 列，取 24 条刚好铺满首屏 */
        const val HOME_ANIME_LIMIT = 24
    }
}
