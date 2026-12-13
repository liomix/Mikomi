package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.map
import com.liomix.mikomi.core.data.mapper.toEntity
import com.liomix.mikomi.core.data.mapper.toModel
import com.liomix.mikomi.core.database.dao.AnimeDao
import com.liomix.mikomi.core.database.dao.EpisodeDao
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.Episode
import com.liomix.mikomi.core.network.MikomiApi
import com.liomix.mikomi.core.network.safeApiCall
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class OfflineFirstAnimeRepository @Inject constructor(
    private val api: MikomiApi,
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

    override suspend fun refreshTrending(): DataResult<Unit> =
        safeApiCall { api.trending() }.map { dtos ->
            animeDao.replaceTrending(dtos.map { it.toEntity(isTrending = true) })
        }

    override suspend fun refreshAnime(id: String): DataResult<Unit> =
        safeApiCall {
            val anime = api.anime(id)
            val episodes = api.episodes(id)
            animeDao.upsertAll(listOf(anime.toEntity()))
            episodeDao.upsertAll(episodes.map { it.toEntity() })
        }

    override suspend fun search(query: String): DataResult<List<Anime>> =
        safeApiCall { api.search(query) }.map { dtos ->
            val entities = dtos.map { it.toEntity() }
            animeDao.upsertAll(entities)
            entities.map { it.toModel() }
        }

    override suspend fun setFavorite(id: String, favorite: Boolean) {
        animeDao.setFavorite(id, favorite)
    }
}
