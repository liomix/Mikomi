package com.liomix.mikomi.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.liomix.mikomi.core.database.entity.HomeAniSectionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HomeAniSectionDao {

    /** 订阅首页动漫区缓存，按展示顺序返回 */
    @Query("SELECT * FROM home_ani_section ORDER BY position ASC")
    fun observeAll(): Flow<List<HomeAniSectionEntity>>

    /** 最近一次写入缓存的时间；空表返回 null，仓库据此判断是否过期 */
    @Query("SELECT MAX(updatedAtEpochMs) FROM home_ani_section")
    suspend fun lastUpdatedAt(): Long?

    @Upsert
    suspend fun upsertAll(items: List<HomeAniSectionEntity>)

    @Query("DELETE FROM home_ani_section")
    suspend fun clear()

    /** 整批替换首页动漫区缓存，避免旧条目残留 */
    @Transaction
    suspend fun replaceAll(items: List<HomeAniSectionEntity>) {
        clear()
        upsertAll(items)
    }
}
