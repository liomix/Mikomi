package com.liomix.mikomi.core.data.source.local

import com.liomix.mikomi.core.data.source.local.mapper.toAnime
import com.liomix.mikomi.core.data.source.local.mapper.toCarousel
import com.liomix.mikomi.core.data.source.local.mapper.toCarouselEntity
import com.liomix.mikomi.core.data.source.local.mapper.toHomeAniSectionEntity
import com.liomix.mikomi.core.database.dao.CarouselDao
import com.liomix.mikomi.core.database.dao.HomeAniSectionDao
import com.liomix.mikomi.core.database.entity.HomeAniSectionMetaEntity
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
 * - 写入按整批替换并同时落分页游标（同一事务），并落上调用方给的缓存时间；
 * - `...LastUpdatedAt()` 给仓库的缓存策略判断是否过期；空表返回 null。
 */
class MikomiLocalSource @Inject constructor(
    private val homeAniSectionDao: HomeAniSectionDao,
    private val carouselDao: CarouselDao,
) {

    /** 首页动漫区缓存：按展示顺序订阅当前已加载的番剧 */
    fun observeHomeAniSection(): Flow<List<Anime>> =
        homeAniSectionDao.observeAll().map { entities -> entities.map { it.toAnime() } }

    /** 首页动漫区是否已到末页（本地游标，未写过时视为还有下一页） */
    fun observeHomeAniSectionEndReached(): Flow<Boolean> =
        homeAniSectionDao.observeMeta().map { meta -> meta?.endReached ?: false }

    /** 读取当前缓存快照：加载下一页时与已有条目合并、重排用 */
    suspend fun homeAniSectionSnapshot(): List<Anime> =
        homeAniSectionDao.getAll().map { it.toAnime() }

    /** 下一次向数据源请求的 offset */
    suspend fun homeAniSectionNextOffset(): Int = homeAniSectionDao.getMeta()?.nextOffset ?: 0

    /** 当前游标是否已经到末页 */
    suspend fun homeAniSectionEndReached(): Boolean = homeAniSectionDao.getMeta()?.endReached ?: false

    /**
     * 整批替换首页动漫区缓存并落游标：列表顺序即展示顺序。
     * 刷新首屏与追加下一页都走这里，条目表与游标表在同一个事务里落盘。
     */
    suspend fun replaceHomeAniSection(
        items: List<Anime>,
        updatedAtEpochMs: Long,
        nextOffset: Int,
        endReached: Boolean,
    ) {
        homeAniSectionDao.replaceAll(
            items = items.mapIndexed { position, anime ->
                anime.toHomeAniSectionEntity(position = position, updatedAtEpochMs = updatedAtEpochMs)
            },
            meta = HomeAniSectionMetaEntity(
                nextOffset = nextOffset,
                endReached = endReached,
            ),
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
            items = items.map { carousel -> carousel.toCarouselEntity(updatedAtEpochMs = updatedAtEpochMs) },
        )
    }

    /** 首页轮播缓存最近写入时间；无缓存为 null */
    suspend fun carouselLastUpdatedAt(): Long? = carouselDao.lastUpdatedAt()
}
