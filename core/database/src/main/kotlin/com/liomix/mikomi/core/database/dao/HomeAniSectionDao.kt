package com.liomix.mikomi.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.liomix.mikomi.core.database.entity.HomeAniSectionEntity
import com.liomix.mikomi.core.database.entity.HomeAniSectionMetaEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HomeAniSectionDao {

    /** 订阅首页动漫区缓存，按展示顺序返回 */
    @Query("SELECT * FROM home_ani_section ORDER BY position ASC")
    fun observeAll(): Flow<List<HomeAniSectionEntity>>

    /** 一次读取当前全部缓存：加载下一页时与已有条目合并、重排 */
    @Query("SELECT * FROM home_ani_section ORDER BY position ASC")
    suspend fun getAll(): List<HomeAniSectionEntity>

    /** 订阅分页游标（可能为空：还没写过） */
    @Query("SELECT * FROM home_ani_section_meta WHERE id = 0")
    fun observeMeta(): Flow<HomeAniSectionMetaEntity?>

    /** 读取分页游标（可能为空：还没写过） */
    @Query("SELECT * FROM home_ani_section_meta WHERE id = 0")
    suspend fun getMeta(): HomeAniSectionMetaEntity?

    /** 最近一次写入缓存的时间；空表返回 null，仓库据此判断是否过期 */
    @Query("SELECT MAX(updatedAtEpochMs) FROM home_ani_section")
    suspend fun lastUpdatedAt(): Long?

    @Upsert
    suspend fun upsertAll(items: List<HomeAniSectionEntity>)

    @Upsert
    suspend fun upsertMeta(meta: HomeAniSectionMetaEntity)

    @Query("DELETE FROM home_ani_section")
    suspend fun clear()

    /** 整批替换首页动漫区缓存并同时落游标，避免旧条目残留或游标与列表不一致 */
    @Transaction
    suspend fun replaceAll(items: List<HomeAniSectionEntity>, meta: HomeAniSectionMetaEntity) {
        clear()
        upsertAll(items)
        upsertMeta(meta)
    }
}
