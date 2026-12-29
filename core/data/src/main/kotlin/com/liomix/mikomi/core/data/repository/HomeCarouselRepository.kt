package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.model.Carousel
import kotlinx.coroutines.flow.Flow

/**
 * 首页轮播区的数据接口：与首页动漫区（[HomeAnimeSectionRepository]）分开取数。
 *
 * 页面只依赖这个抽象，不知道背后是 Mikomi 静态 JSON、自己的后端还是 Room 缓存；
 * 本地库是单一事实源：订阅读缓存，刷新成功后整批回写本地。
 */
interface HomeCarouselRepository {

    /** 订阅首页轮播列表（来自本地缓存，已按展示顺序排好） */
    fun observeHomeCarousel(): Flow<List<Carousel>>

    /**
     * 缓存为空或超过有效期时拉取 Mikomi 静态 JSON 并回写本地；[force] 为 true 时忽略 TTL 强制刷新。
     * 刷新失败时保持原缓存不变。
     */
    suspend fun refreshHomeCarousel(force: Boolean = false): DataResult<Unit>
}
