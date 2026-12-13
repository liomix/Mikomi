package com.liomix.mikomi.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "anime")
data class AnimeEntity(
    @PrimaryKey val id: String,
    val title: String,
    val originalTitle: String? = null,
    val coverUrl: String? = null,
    val bannerUrl: String? = null,
    val synopsis: String? = null,
    val genres: List<String> = emptyList(),
    val status: String = "unknown",
    val rating: Double? = null,
    val totalEpisodes: Int? = null,
    val releaseYear: Int? = null,
    val studio: String? = null,
    val isTrending: Boolean = false,
    val isFavorite: Boolean = false,
)
