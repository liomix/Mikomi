package com.liomix.mikomi.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.liomix.mikomi.core.database.entity.HomeAnimeSectionEntity
import com.liomix.mikomi.core.database.entity.HomeAnimeSectionMetaEntity
import kotlinx.coroutines.flow.Flow

/**
 * 首页动漫区缓存的一次性快照行：条目 + 游标末页状态来自同一条查询。
 *
 * 没有条目只有游标时会有一行 [id] 等条目列为 null 的记录；游标未写入时为空列表。
 */
data class HomeAnimeSnapshotRow(
    val id: String? = null,
    val title: String? = null,
    val coverUrl: String? = null,
    val bannerUrl: String? = null,
    val endReached: Boolean = false,
)

@Dao
interface HomeAnimeSectionDao {

    /**
     * 订阅首页动漫区快照：条目与末页状态在**同一条 SQL** 里取出。
     *
     * 不用两条 Flow 再 combine，避免一次写入后短暂出现「新游标 + 旧列表」；
     * 查询同时涉及两张表，Room 会在任一张表变化时一起重新发射。
     */
    @Query(
        """
        SELECT i.id AS id, i.title AS title, i.coverUrl AS coverUrl,
               i.bannerUrl AS bannerUrl, m.endReached AS endReached
        FROM home_anime_section_meta AS m
        LEFT JOIN home_anime_section AS i ON 1 = 1
        WHERE m.id = 0
        ORDER BY i.position ASC
        """,
    )
    fun observeSnapshot(): Flow<List<HomeAnimeSnapshotRow>>

    /** 一次读取当前全部缓存：加载下一页时检查已有 id 去重用 */
    @Query("SELECT * FROM home_anime_section ORDER BY position ASC")
    suspend fun getAll(): List<HomeAnimeSectionEntity>

    /** 已有条目数：追加下一页时作为新条目的起始 position */
    @Query("SELECT COUNT(*) FROM home_anime_section")
    suspend fun count(): Int

    /** 读取分页游标（可能为空：还没写过） */
    @Query("SELECT * FROM home_anime_section_meta WHERE id = 0")
    suspend fun getMeta(): HomeAnimeSectionMetaEntity?

    @Upsert
    suspend fun upsertAll(items: List<HomeAnimeSectionEntity>)

    @Upsert
    suspend fun upsertMeta(meta: HomeAnimeSectionMetaEntity)

    @Query("DELETE FROM home_anime_section")
    suspend fun clear()

    /** 整批替换首页动漫区缓存并同时落游标，避免旧条目残留或游标与列表不一致 */
    @Transaction
    suspend fun replaceAll(items: List<HomeAnimeSectionEntity>, meta: HomeAnimeSectionMetaEntity) {
        clear()
        upsertAll(items)
        upsertMeta(meta)
    }

    /** 追加下一页：只插新条目并推进游标，已有条目原地不动 */
    @Transaction
    suspend fun append(items: List<HomeAnimeSectionEntity>, meta: HomeAnimeSectionMetaEntity) {
        upsertAll(items)
        upsertMeta(meta)
    }
}
