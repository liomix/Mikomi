package com.liomix.mikomi.core.network.mikomi.client

import com.liomix.mikomi.core.network.mikomi.dto.CarouselListDto
import com.liomix.mikomi.core.network.mikomi.dto.SearchHotListDto
import retrofit2.http.GET

/**
 * Mikomi 自有资源仓库（`https://liomix.github.io/Mikomi-Res/`）的 Retrofit 接口。
 *
 * 和 Bangumi 数据源分开：这里只读 App 自己维护的配置与运营内容（轮播等），
 * 目前托管在 GitHub 仓库、由 GitHub Pages 发布静态 JSON，以后换自己的后端只改装配。
 */
interface MikomiApi {

    /**
     * 首页轮播列表：`GET carousel/carousel.json`（稳定文件名，配置更新直接覆盖并 push）。
     *
     * 数据源就是 **Git 仓库**：在 Mikomi-Res 里改 `carousel/carousel.json` 并 push，
     * Pages 重新发布后 App 即可读到；不走 Bangumi，也没有其他来源。
     */
    @GET("carousel/carousel.json")
    suspend fun getCarousels(): CarouselListDto

    /**
     * 搜索页热搜配置：`GET search-hot/search_hot.json`。
     *
     * 与轮播同属 Mikomi-Res 静态资源（自己维护的运营内容），不走 Bangumi；
     * 改 JSON 并 push 后由 GitHub Pages 发布，App 按缓存 TTL 读取。
     */
    @GET("search-hot/search_hot.json")
    suspend fun getSearchHots(): SearchHotListDto
}
