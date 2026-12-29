package com.liomix.mikomi.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.liomix.mikomi.core.database.entity.AnimeEpisodeTitleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AnimeEpisodeTitleDao {

    @Query("SELECT * FROM anime_episode_title WHERE animeId = :animeId ORDER BY number ASC")
    fun observeByAnime(animeId: String): Flow<List<AnimeEpisodeTitleEntity>>

    @Query("SELECT * FROM anime_episode_title WHERE animeId = :animeId ORDER BY number ASC")
    suspend fun findByAnime(animeId: String): List<AnimeEpisodeTitleEntity>

    @Query("DELETE FROM anime_episode_title WHERE animeId = :animeId")
    suspend fun deleteByAnime(animeId: String)

    @Upsert
    suspend fun upsertAll(items: List<AnimeEpisodeTitleEntity>)

    /**
     * 整段替换某部番剧的小标题：内容一致时不写库，避免 Room 白触发一轮页面重组；
     * 条数变少（如更正了集数）时旧行一并清掉。
     */
    @Transaction
    suspend fun replaceForAnime(animeId: String, items: List<AnimeEpisodeTitleEntity>) {
        if (findByAnime(animeId) == items) return
        deleteByAnime(animeId)
        if (items.isNotEmpty()) upsertAll(items)
    }
}
