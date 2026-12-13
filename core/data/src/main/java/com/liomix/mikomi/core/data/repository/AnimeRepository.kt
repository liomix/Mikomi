package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.Episode
import kotlinx.coroutines.flow.Flow

/**
 * 订阅式读取 + 显式刷新。
 *
 * UI 永远订阅 Flow（本地库是单一事实源），网络只负责把数据写回本地，
 * 因此离线、旋转屏幕、返回栈重建都不需要额外逻辑。
 */
interface AnimeRepository {

    fun observeTrending(): Flow<List<Anime>>

    fun observeFavorites(): Flow<List<Anime>>

    fun observeAnime(id: String): Flow<Anime?>

    fun observeEpisodes(animeId: String): Flow<List<Episode>>

    suspend fun refreshTrending(): DataResult<Unit>

    suspend fun refreshAnime(id: String): DataResult<Unit>

    suspend fun search(query: String): DataResult<List<Anime>>

    suspend fun setFavorite(id: String, favorite: Boolean)
}
