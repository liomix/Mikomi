package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.model.Anime

/**
 * 首页轮播区的数据接口：与首页动漫区（[HomeAniSectionRepository]）分开取数。
 *
 * 轮播出「带大图的一组推荐」，不是海报墙的一个子集；页面只依赖这个抽象，
 * 不知道背后是 Bangumi、缓存还是别家。
 */
interface HomeCarouselRepository {

    /** 获取首页轮播的动画列表 */
    suspend fun getHomeCarousel(): DataResult<List<Anime>>
}
