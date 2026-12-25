package com.liomix.mikomi.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.liomix.mikomi.core.database.entity.VideoSourceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoSourceDao {

    /** 订阅全部已安装视频源，按展示顺序返回；同序按 id 稳定排序 */
    @Query("SELECT * FROM video_source ORDER BY position ASC, id ASC")
    fun observeAll(): Flow<List<VideoSourceEntity>>

    /** 一次读取全部源：播种比对与取规则原文用 */
    @Query("SELECT * FROM video_source ORDER BY position ASC, id ASC")
    suspend fun getAll(): List<VideoSourceEntity>

    @Query("SELECT * FROM video_source WHERE id = :id")
    suspend fun findById(id: String): VideoSourceEntity?

    @Upsert
    suspend fun upsert(source: VideoSourceEntity)

    @Upsert
    suspend fun upsertAll(sources: List<VideoSourceEntity>)

    @Query("DELETE FROM video_source WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE video_source SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("UPDATE video_source SET position = :position WHERE id = :id")
    suspend fun setPosition(id: String, position: Int)

    /** 按传入顺序重排全部源：下标即 position */
    @Transaction
    suspend fun reorder(ids: List<String>) {
        ids.forEachIndexed { index, id -> setPosition(id, index) }
    }
}
