package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.common.AppError
import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.ErrorKind
import com.liomix.mikomi.core.data.mapper.toModel
import com.liomix.mikomi.core.database.dao.AnimeDao
import com.liomix.mikomi.core.database.dao.EpisodeDao
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.Episode
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * OfflineFirst 仓库实现。Bangumi 数据源（BangumiSource）接入前，刷新类方法先返回未接入错误，
 * 读路径保持订阅本地 Room（离线优先链路不变）。
 */
class OfflineFirstAnimeRepository @Inject constructor(
    private val animeDao: AnimeDao,
    private val episodeDao: EpisodeDao,
) : AnimeRepository {

    override fun observeTrending(): Flow<List<Anime>> =
        animeDao.observeTrending().map { entities -> entities.map { it.toModel() } }

    override fun observeFavorites(): Flow<List<Anime>> =
        animeDao.observeFavorites().map { entities -> entities.map { it.toModel() } }

    override fun observeAnime(id: String): Flow<Anime?> =
        animeDao.observeById(id).map { it?.toModel() }

    override fun observeEpisodes(animeId: String): Flow<List<Episode>> =
        episodeDao.observeByAnime(animeId).map { entities -> entities.map { it.toModel() } }

    override suspend fun refreshTrending(): DataResult<Unit> = dataSourceNotReady()

    override suspend fun refreshAnime(id: String): DataResult<Unit> = dataSourceNotReady()

    override suspend fun search(query: String): DataResult<List<Anime>> = dataSourceNotReady()

    override suspend fun setFavorite(id: String, favorite: Boolean) {
        animeDao.setFavorite(id, favorite)
    }

    private fun dataSourceNotReady(): DataResult.Failure =
        DataResult.Failure(AppError(ErrorKind.Unknown, "Bangumi 数据源尚未接入"))
}
