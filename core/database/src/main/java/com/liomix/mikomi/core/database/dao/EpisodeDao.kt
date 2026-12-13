package com.liomix.mikomi.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.liomix.mikomi.core.database.entity.EpisodeEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EpisodeDao {

    @Query("SELECT * FROM episode WHERE animeId = :animeId ORDER BY number ASC")
    fun observeByAnime(animeId: String): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episode WHERE id = :id")
    suspend fun findById(id: String): EpisodeEntity?

    @Upsert
    suspend fun upsertAll(items: List<EpisodeEntity>)
}
