package com.liomix.mikomi.core.data.source.local

import com.liomix.mikomi.core.data.source.local.mapper.toAnime
import com.liomix.mikomi.core.data.source.local.mapper.toCarousel
import com.liomix.mikomi.core.data.source.local.mapper.toCarouselEntity
import com.liomix.mikomi.core.data.source.local.mapper.toHomeAniSectionEntity
import com.liomix.mikomi.core.database.dao.CarouselDao
import com.liomix.mikomi.core.database.dao.HomeAniSectionDao
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.Carousel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 本地数据的统一出口：仓库只认这个类，不直接碰 DAO 与 Room 实体。
 *
 * 读写两侧都在这里收口：
 * - 订阅返回 `core:model` 的 Flow，实体与字段映射全部归 `source/local/mapper`；
 * - 写入按整批替换（先清后写在同一事务里），并落上调用方给的缓存时间；
 * - `...LastUpdatedAt()` 给仓库的缓存策略判断是否过期；空表返回 null。
 */
class MikomiLocalSource @Inject constructor(
    private val homeAniSectionDao: HomeAniSectionDao,
    private val carouselDao: CarouselDao,
) {

    /** 首页动漫区缓存：按展示顺序订阅靠前的一批番剧 */
    fun observeHomeAniSection(): Flow<List<Anime>> =
        homeAniSectionDao.observeAll().map { entities -> entities.map { it.toAnime() } }

    /** 整批替换首页动漫区缓存：列表顺序即展示顺序 */
    suspend fun replaceHomeAniSection(items: List<Anime>, updatedAtEpochMs: Long) {
        homeAniSectionDao.replaceAll(
            items.mapIndexed { position, anime ->
                anime.toHomeAniSectionEntity(position = position, updatedAtEpochMs = updatedAtEpochMs)
            },
        )
    }

    /** 首页动漫区缓存最近写入时间；无缓存为 null */
    suspend fun homeAniSectionLastUpdatedAt(): Long? = homeAniSectionDao.lastUpdatedAt()

    /** 首页轮播缓存：按 sort 排好订阅 */
    fun observeCarousel(): Flow<List<Carousel>> =
        carouselDao.observeAll().map { entities -> entities.map { it.toCarousel() } }

    /** 整批替换首页轮播缓存 */
    suspend fun replaceCarousel(items: List<Carousel>, updatedAtEpochMs: Long) {
        carouselDao.replaceAll(
            items.map { carousel -> carousel.toCarouselEntity(updatedAtEpochMs = updatedAtEpochMs) },
        )
    }

    /** 首页轮播缓存最近写入时间；无缓存为 null */
    suspend fun carouselLastUpdatedAt(): Long? = carouselDao.lastUpdatedAt()
}
