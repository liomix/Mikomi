package com.liomix.mikomi.core.data.source.mikomi

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.map
import com.liomix.mikomi.core.model.Carousel
import com.liomix.mikomi.core.model.SearchHot
import com.liomix.mikomi.core.network.mikomi.client.MikomiApi
import com.liomix.mikomi.core.network.safeApiCall
import javax.inject.Inject

/**
 * Mikomi 自有资源的数据源出口：只认 [MikomiApi]，对外吐 `core:model`。
 *
 * 目前读的是我们自己 GitHub Pages 托管的静态 JSON，是轮播的唯一数据来源；
 * 以后接自己的后端时，
 * 新增一个同职责的 BackendSource 换掉仓库里的注入即可，仓库接口与页面都不动。
 */
class MikomiSource @Inject constructor(
    private val api: MikomiApi,
) {

    /** 首页轮播列表：读 `carousel/carousel.json` 并映射为领域模型 */
    suspend fun getHomeCarousels(): DataResult<List<Carousel>> =
        safeApiCall { api.getCarousels() }
            .map { response -> response.carousels.map { it.toCarousel() } }

    /**
     * 搜索页热搜列表：读 `search-hot/search_hot.json` 并映射为领域模型（未知分类丢弃）。
     *
     * @param cacheBust 强制刷新时打破 CDN 缓存，确保拿到远端最新配置
     */
    suspend fun getSearchHots(cacheBust: Boolean = false): DataResult<List<SearchHot>> =
        safeApiCall {
            api.getSearchHots(cacheBust = if (cacheBust) System.currentTimeMillis() else null)
        }.map { response -> response.items.mapNotNull { it.toSearchHot() } }
}
