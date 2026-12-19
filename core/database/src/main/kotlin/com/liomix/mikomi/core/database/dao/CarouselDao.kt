package com.liomix.mikomi.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.liomix.mikomi.core.database.entity.CarouselEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CarouselDao {

    /** 订阅首页轮播缓存，按展示顺序返回，同权按 id 稳定排序 */
    @Query("SELECT * FROM carousel ORDER BY sort ASC, id ASC")
    fun observeAll(): Flow<List<CarouselEntity>>

    /** 最近一次写入缓存的时间；空表返回 null，仓库据此判断是否过期 */
    @Query("SELECT MAX(updatedAtEpochMs) FROM carousel")
    suspend fun lastUpdatedAt(): Long?

    @Upsert
    suspend fun upsertAll(items: List<CarouselEntity>)

    @Query("DELETE FROM carousel")
    suspend fun clear()

    /** 整批替换轮播缓存，避免下线的运营条目残留 */
    @Transaction
    suspend fun replaceAll(items: List<CarouselEntity>) {
        clear()
        upsertAll(items)
    }
}
