package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.model.Carousel

/**
 * 首页轮播区的数据接口：与首页动漫区（[HomeAniSectionRepository]）分开取数。
 *
 * 页面只依赖这个抽象，不知道背后是 Mikomi 静态 JSON、自己的后端还是缓存；
 * 换实现只换 [impl.HomeCarouselRepositoryImpl] 的依赖与 DI 绑定。
 */
interface HomeCarouselRepository {

    /** 获取首页轮播列表（已过滤无效项并按展示顺序排好） */
    suspend fun getHomeCarousel(): DataResult<List<Carousel>>
}
