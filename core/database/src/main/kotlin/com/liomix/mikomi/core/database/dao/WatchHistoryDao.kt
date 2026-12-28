package com.liomix.mikomi.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.liomix.mikomi.core.database.entity.WatchHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchHistoryDao {

    /** 全部观看记录：最近观看的在前 */
    @Query("SELECT * FROM watch_history ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<WatchHistoryEntity>>

    @Upsert
    suspend fun upsert(entry: WatchHistoryEntity)

    @Query("DELETE FROM watch_history WHERE animeId IN (:animeIds)")
    suspend fun deleteByAnimeIds(animeIds: List<String>)

    @Query("DELETE FROM watch_history")
    suspend fun clear()
}
