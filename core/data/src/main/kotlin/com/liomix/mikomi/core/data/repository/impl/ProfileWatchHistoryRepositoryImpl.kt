package com.liomix.mikomi.core.data.repository.impl

import com.liomix.mikomi.core.data.repository.ProfileWatchHistoryRepository
import com.liomix.mikomi.core.database.dao.WatchHistoryDao
import com.liomix.mikomi.core.database.entity.WatchHistoryEntity
import com.liomix.mikomi.core.model.WatchHistory
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 观看历史仓库实现：Room 本地表直读直写，顺序由 DAO 查询保证（最近观看在前） */
class ProfileWatchHistoryRepositoryImpl @Inject constructor(
    private val dao: WatchHistoryDao,
) : ProfileWatchHistoryRepository {

    override val history: Flow<List<WatchHistory>> =
        dao.observeAll().map { rows -> rows.map { it.toModel() } }

    override suspend fun record(entry: WatchHistory) {
        dao.upsert(entry.toEntity())
    }

    override suspend fun remove(animeIds: Collection<String>) {
        if (animeIds.isEmpty()) return
        dao.deleteByAnimeIds(animeIds.toList())
    }

    override suspend fun clear() {
        dao.clear()
    }
}

private fun WatchHistoryEntity.toModel(): WatchHistory = WatchHistory(
    animeId = animeId,
    episodeId = episodeId,
    animeTitle = animeTitle,
    episodeNumber = episodeNumber,
    episodeTitle = episodeTitle,
    coverUrl = coverUrl,
    sourceId = sourceId,
    sourceName = sourceName,
    lineName = lineName,
    positionMs = positionMs,
    durationMs = durationMs,
    updatedAtEpochMs = updatedAtEpochMs,
)

private fun WatchHistory.toEntity(): WatchHistoryEntity = WatchHistoryEntity(
    animeId = animeId,
    episodeId = episodeId,
    animeTitle = animeTitle,
    episodeNumber = episodeNumber,
    episodeTitle = episodeTitle,
    coverUrl = coverUrl,
    sourceId = sourceId,
    sourceName = sourceName,
    lineName = lineName,
    positionMs = positionMs,
    durationMs = durationMs,
    updatedAtEpochMs = updatedAtEpochMs,
)
