package com.liomix.mikomi.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.liomix.mikomi.core.database.entity.AnimeCreditsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AnimeCreditsDao {

    /** 订阅某部番剧的全部主创：按类别 + 类别内顺序排好 */
    @Query("SELECT * FROM anime_credit WHERE animeId = :animeId ORDER BY kind ASC, position ASC")
    fun observeByAnime(animeId: String): Flow<List<AnimeCreditsEntity>>

    @Upsert
    suspend fun upsertAll(items: List<AnimeCreditsEntity>)

    @Query("DELETE FROM anime_credit WHERE animeId = :animeId AND kind = :kind")
    suspend fun clearKind(animeId: String, kind: String)

    /**
     * 整段替换某一类别的主创（角色或制作人员），同事务内先删后写：
     * 两段各自刷新，一边成功不会动另一边已经缓存好的内容。
     */
    @Transaction
    suspend fun replaceKind(animeId: String, kind: String, items: List<AnimeCreditsEntity>) {
        clearKind(animeId, kind)
        upsertAll(items)
    }
}
