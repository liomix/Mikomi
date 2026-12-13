package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.Episode
import com.liomix.mikomi.core.model.WatchProgress
import kotlinx.coroutines.flow.Flow

interface PlaybackRepository {

    fun observeContinueWatching(): Flow<List<WatchProgress>>

    suspend fun saveProgress(
        anime: Anime,
        episode: Episode,
        positionMs: Long,
        durationMs: Long,
    )

    suspend fun progressFor(animeId: String, episodeId: String): WatchProgress?
}
