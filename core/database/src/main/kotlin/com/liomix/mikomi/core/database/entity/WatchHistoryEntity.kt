package com.liomix.mikomi.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** 观看历史表：一部番剧只留最近观看的那一集，[updatedAtEpochMs] 用于倒序与展示日期 */
@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey val animeId: String,
    val episodeId: String,
    val animeTitle: String,
    val episodeNumber: Int,
    @ColumnInfo(defaultValue = "")
    val episodeTitle: String = "",
    val coverUrl: String? = null,
    @ColumnInfo(defaultValue = "")
    val sourceId: String = "",
    val sourceName: String = "",
    @ColumnInfo(defaultValue = "")
    val lineName: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
)
