package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.data.mapper.toModel
import com.liomix.mikomi.core.database.dao.WatchProgressDao
import com.liomix.mikomi.core.database.entity.WatchProgressEntity
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.Episode
import com.liomix.mikomi.core.model.WatchProgress
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class DefaultPlaybackRepository @Inject constructor(
    private val watchProgressDao: WatchProgressDao,
) : PlaybackRepository {

    override fun observeContinueWatching(): Flow<List<WatchProgress>> =
        watchProgressDao.observeRecent().map { list -> list.map { it.toModel() } }

    override suspend fun saveProgress(
        anime: Anime,
        episode: Episode,
        positionMs: Long,
        durationMs: Long,
    ) {
        watchProgressDao.upsert(
            WatchProgressEntity(
                animeId = anime.id,
                episodeId = episode.id,
                animeTitle = anime.title,
                episodeNumber = episode.number,
                coverUrl = anime.coverUrl,
                positionMs = positionMs,
                durationMs = durationMs,
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun progressFor(animeId: String, episodeId: String): WatchProgress? =
        watchProgressDao.find(animeId, episodeId)?.toModel()
}
