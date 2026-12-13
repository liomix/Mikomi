package com.liomix.mikomi.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "watch_progress")
data class WatchProgressEntity(
    @PrimaryKey val animeId: String,
    val episodeId: String,
    val animeTitle: String,
    val episodeNumber: Int,
    val coverUrl: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
)
