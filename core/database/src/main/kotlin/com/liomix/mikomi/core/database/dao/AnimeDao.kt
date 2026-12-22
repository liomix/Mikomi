package com.liomix.mikomi.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.liomix.mikomi.core.database.entity.AnimeEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AnimeDao {

    @Query("SELECT * FROM anime WHERE isTrending = 1 ORDER BY rating DESC")
    fun observeTrending(): Flow<List<AnimeEntity>>

    @Query("SELECT * FROM anime WHERE isFavorite = 1 ORDER BY title ASC")
    fun observeFavorites(): Flow<List<AnimeEntity>>

    @Query("SELECT * FROM anime WHERE id = :id")
    fun observeById(id: String): Flow<AnimeEntity?>

    @Query("SELECT * FROM anime WHERE id = :id")
    suspend fun findById(id: String): AnimeEntity?

    @Query("SELECT * FROM anime WHERE title LIKE '%' || :query || '%'")
    fun search(query: String): Flow<List<AnimeEntity>>

    @Upsert
    suspend fun upsertAll(items: List<AnimeEntity>)

    @Query("UPDATE anime SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    /** 整批替换首页推荐流，避免旧数据残留。 */
    @Transaction
    suspend fun replaceTrending(items: List<AnimeEntity>) {
        clearTrendingFlag()
        upsertAll(items.map { it.copy(isTrending = true) })
    }

    @Query("UPDATE anime SET isTrending = 0")
    suspend fun clearTrendingFlag()
}
