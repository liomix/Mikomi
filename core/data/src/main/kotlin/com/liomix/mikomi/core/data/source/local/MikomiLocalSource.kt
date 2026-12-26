package com.liomix.mikomi.core.data.source.local

import com.liomix.mikomi.core.data.source.local.mapper.toAnime
import com.liomix.mikomi.core.data.source.local.mapper.toAnimeCreditsEntity
import com.liomix.mikomi.core.data.source.local.mapper.toAnimeCredits
import com.liomix.mikomi.core.data.source.local.mapper.toAnimeEntity
import com.liomix.mikomi.core.data.source.local.mapper.toAnimeOrNull
import com.liomix.mikomi.core.data.source.local.mapper.toCarousel
import com.liomix.mikomi.core.data.source.local.mapper.toSearchHot
import com.liomix.mikomi.core.data.source.local.mapper.toSearchHotEntity
import com.liomix.mikomi.core.data.source.local.mapper.toCarouselEntity
import com.liomix.mikomi.core.data.source.local.mapper.toHomeAniSectionEntity
import com.liomix.mikomi.core.database.dao.AnimeCreditsDao
import com.liomix.mikomi.core.database.dao.AnimeDao
import com.liomix.mikomi.core.database.dao.CarouselDao
import com.liomix.mikomi.core.database.dao.HomeAniSectionDao
import com.liomix.mikomi.core.database.dao.SearchHotDao
import com.liomix.mikomi.core.database.entity.HomeAniSectionMetaEntity
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.AnimeCredit
import com.liomix.mikomi.core.model.AnimeCredits
import com.liomix.mikomi.core.model.Carousel
import com.liomix.mikomi.core.model.CreditKind
import com.liomix.mikomi.core.model.SearchHot
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 本地数据的统一出口：仓库只认这个类，不直接碰 DAO 与 Room 实体。
 *
 * 读写两侧都在这里收口：
 * - 订阅返回 `core:model` 的 Flow，实体与字段映射全部归 `source/local/mapper`；
 * - 写入只负责条目内容与分页游标（同一事务）；「什么时候刷新过」不写进条目行，
 *   统一由 `core/data/cache` 的刷新时间存储管理。
 */
class MikomiLocalSource @Inject constructor(
    private val homeAniSectionDao: HomeAniSectionDao,
    private val carouselDao: CarouselDao,
    private val searchHotDao: SearchHotDao,
    private val animeDao: AnimeDao,
    private val animeCreditsDao: AnimeCreditsDao,
) {

    /** 首页动漫区快照：按展示顺序订阅当前已加载的番剧与末页状态（同一条查询） */
    fun observeHomeAniSection(): Flow<HomeAniSectionSnapshot> =
        homeAniSectionDao.observeSnapshot().map { rows ->
            HomeAniSectionSnapshot(
                items = rows.mapNotNull { it.toAnimeOrNull() },
                endReached = rows.firstOrNull()?.endReached ?: false,
            )
        }

    /** 读取当前缓存快照：加载下一页时与已有条目合并用 */
    suspend fun homeAniSectionSnapshot(): List<Anime> =
        homeAniSectionDao.getAll().map { it.toAnime() }

    /** 下一次向数据源请求的 offset */
    suspend fun homeAniSectionNextOffset(): Int = homeAniSectionDao.getMeta()?.nextOffset ?: 0

    /** 当前游标是否已经到末页 */
    suspend fun homeAniSectionEndReached(): Boolean = homeAniSectionDao.getMeta()?.endReached ?: false

    /**
     * 整批替换首页动漫区缓存并落游标（刷新首屏用）：列表顺序即展示顺序，
     * 条目表与游标表在同一个事务里落盘。
     */
    suspend fun replaceHomeAniSection(
        items: List<Anime>,
        nextOffset: Int,
        endReached: Boolean,
    ) {
        homeAniSectionDao.replaceAll(
            items = items.mapIndexed { position, anime ->
                anime.toHomeAniSectionEntity(position = position)
            },
            meta = HomeAniSectionMetaEntity(
                nextOffset = nextOffset,
                endReached = endReached,
            ),
        )
    }

    /**
     * 追加下一页（加载更多用）：只插入新条目，position 接在已有条目之后；
     * 已有行不重写，游标与末页状态和插入放在同一个事务里。
     */
    suspend fun appendHomeAniSection(
        newItems: List<Anime>,
        nextOffset: Int,
        endReached: Boolean,
    ) {
        val startPosition = homeAniSectionDao.count()
        homeAniSectionDao.append(
            items = newItems.mapIndexed { index, anime ->
                anime.toHomeAniSectionEntity(position = startPosition + index)
            },
            meta = HomeAniSectionMetaEntity(
                nextOffset = nextOffset,
                endReached = endReached,
            ),
        )
    }

    /** 首页轮播缓存：按 sort 排好订阅 */
    fun observeCarousel(): Flow<List<Carousel>> =
        carouselDao.observeAll().map { entities -> entities.map { it.toCarousel() } }

    /** 读取当前轮播缓存：刷新时与远端结果比对用 */
    suspend fun homeCarouselSnapshot(): List<Carousel> =
        carouselDao.getAll().map { it.toCarousel() }

    /** 整批替换首页轮播缓存 */
    suspend fun replaceCarousel(items: List<Carousel>) {
        carouselDao.replaceAll(items = items.map { it.toCarouselEntity() })
    }

    /** 搜索页热搜缓存：按展示顺序订阅，未知分类的脏行直接跳过 */
    fun observeSearchHot(): Flow<List<SearchHot>> =
        searchHotDao.observeAll().map { entities -> entities.mapNotNull { it.toSearchHot() } }

    /** 读取当前热搜缓存：刷新时与远端结果比对用 */
    suspend fun searchHotSnapshot(): List<SearchHot> =
        searchHotDao.getAll().mapNotNull { it.toSearchHot() }

    /** 整批替换搜索页热搜缓存 */
    suspend fun replaceSearchHot(items: List<SearchHot>) {
        searchHotDao.replaceAll(items = items.map { it.toSearchHotEntity() })
    }

    /** 订阅某部番剧的角色与主创；本地还没写过时两段都是空列表 */
    fun observeCredits(animeId: String): Flow<AnimeCredits> =
        animeCreditsDao.observeByAnime(animeId).map { rows -> rows.toAnimeCredits() }

    /** 回写某一类别的全部主创（角色或制作人员），同类别整段替换 */
    suspend fun saveCredits(animeId: String, kind: CreditKind, items: List<AnimeCredit>) {
        animeCreditsDao.replaceKind(
            animeId = animeId,
            kind = kind.name,
            items = items.mapIndexed { index, credit -> credit.toAnimeCreditsEntity(animeId, kind, index) },
        )
    }

    /** 订阅某部番剧的基础数据缓存（基础事实 / 简介 / 标签 / 收藏）；本地还没写过时为 null */
    fun observeAnime(animeId: String): Flow<Anime?> =
        animeDao.observeById(animeId).map { it?.toAnime() }

    /**
     * 设置收藏标记：本地已有这一行就只改标记（保留首页推荐位等其它状态）；
     * 还没有这一行时用传入的 [anime] 建行 —— 否则 `UPDATE` 落空，点了收藏界面却没变化。
     */
    suspend fun setFavorite(anime: Anime, favorite: Boolean) {
        val existing = animeDao.findById(anime.id)
        if (existing != null) {
            animeDao.setFavorite(anime.id, favorite)
        } else {
            animeDao.upsertAll(
                listOf(
                    anime.copy(isFavorite = favorite).toAnimeEntity(
                        isTrending = false,
                        isFavorite = favorite,
                    ),
                ),
            )
        }
    }

    /**
     * 回写详情基础数据：保留已有行的首页/收藏标记，字段完全一致时不写库，
     * 避免 Room 白触发一轮页面重组。
     */
    suspend fun saveAnime(anime: Anime) {
        val existing = animeDao.findById(anime.id)
        val merged = anime.copy(isFavorite = existing?.isFavorite ?: anime.isFavorite)
        if (existing?.toAnime() == merged) return
        animeDao.upsertAll(
            listOf(
                merged.toAnimeEntity(
                    isTrending = existing?.isTrending ?: false,
                    isFavorite = merged.isFavorite,
                ),
            ),
        )
    }
}
