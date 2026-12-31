package com.liomix.mikomi.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.liomix.mikomi.core.database.entity.DanmakuCacheEntity

/**
 * 弹幕缓存表读写：一集一行，读不到（null）表示未缓存或已清掉。
 * 只做单表存取，TTL 新旧判断与源是否可用由数据层根据行内容决定。
 */
@Dao
interface DanmakuDao {

    /** 读某部番剧某一集的缓存行 */
    @Query("SELECT * FROM danmaku_cache WHERE animeId = :animeId AND episodeId = :episodeId")
    suspend fun find(animeId: String, episodeId: String): DanmakuCacheEntity?

    /** 写入或覆盖某一集的缓存 */
    @Upsert
    suspend fun upsert(entry: DanmakuCacheEntity)

    /** 清掉某一集的缓存 */
    @Query("DELETE FROM danmaku_cache WHERE animeId = :animeId AND episodeId = :episodeId")
    suspend fun delete(animeId: String, episodeId: String)

    /** 清掉整部番剧的所有弹幕缓存（番剧删除 / 整部清理时用） */
    @Query("DELETE FROM danmaku_cache WHERE animeId = :animeId")
    suspend fun deleteByAnime(animeId: String)

    /** 清空全部弹幕缓存 */
    @Query("DELETE FROM danmaku_cache")
    suspend fun clear()
}
