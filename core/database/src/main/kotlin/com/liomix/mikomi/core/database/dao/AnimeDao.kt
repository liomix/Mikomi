package com.liomix.mikomi.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.liomix.mikomi.core.database.entity.AnimeEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AnimeDao {

    @Query("SELECT * FROM anime WHERE isTrending = 1 ORDER BY rating DESC")
    fun observeTrending(): Flow<List<AnimeEntity>>

    /** 全部已收藏番剧：最近收藏在前，同一时刻按标题稳定排序 */
    @Query(
        "SELECT * FROM anime WHERE isCollected = 1 ORDER BY collectedAtEpochMs DESC, title ASC",
    )
    fun observeCollected(): Flow<List<AnimeEntity>>

    @Query("SELECT * FROM anime WHERE id = :id")
    fun observeById(id: String): Flow<AnimeEntity?>

    @Query("SELECT * FROM anime WHERE id = :id")
    suspend fun findById(id: String): AnimeEntity?

    @Query("SELECT * FROM anime WHERE title LIKE '%' || :query || '%'")
    fun search(query: String): Flow<List<AnimeEntity>>

    @Upsert
    suspend fun upsertAll(items: List<AnimeEntity>)

    /**
     * 收藏 / 取消收藏：在同一个事务里读改写整行 —— 已有行只改标记与收藏时间
     * （保留首页推荐位等其它状态，也不拿调用方带来的旧内容覆盖缓存），
     * 还没有这一行且确实要收藏时才用传入的 [entity] 建行；取消一个不存在的收藏是空操作。
     */
    @Transaction
    suspend fun setCollected(entity: AnimeEntity, collected: Boolean, collectedAtEpochMs: Long) {
        val existing = findById(entity.id)
        if (existing == null && !collected) return
        val updated = (existing ?: entity).copy(
            isCollected = collected,
            collectedAtEpochMs = if (collected) collectedAtEpochMs else 0L,
        )
        if (updated != existing) upsertAll(listOf(updated))
    }

    /**
     * 回写详情基础数据：同一事务内读改写，保留已有行上的首页标记、收藏标记与收藏时间；
     * 字段完全一致时不写库，避免 Room 白触发一轮页面重组。
     */
    @Transaction
    suspend fun saveDetail(entity: AnimeEntity) {
        val existing = findById(entity.id)
        val merged = if (existing == null) {
            entity
        } else {
            entity.copy(
                isTrending = existing.isTrending,
                isCollected = existing.isCollected,
                collectedAtEpochMs = existing.collectedAtEpochMs,
            )
        }
        if (merged != existing) upsertAll(listOf(merged))
    }

    /** 批量取消收藏（只改标记，不删行，保留详情缓存） */
    @Query("UPDATE anime SET isCollected = 0, collectedAtEpochMs = 0 WHERE id IN (:ids)")
    suspend fun clearCollected(ids: List<String>)

    /** 整批替换首页推荐流，避免旧数据残留。 */
    @Transaction
    suspend fun replaceTrending(items: List<AnimeEntity>) {
        clearTrendingFlag()
        upsertAll(items.map { it.copy(isTrending = true) })
    }

    @Query("UPDATE anime SET isTrending = 0")
    suspend fun clearTrendingFlag()
}
