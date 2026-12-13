package com.liomix.mikomi.core.model

/** 一条观看记录，驱动首页「继续观看」与进度恢复。 */
data class WatchProgress(
    val animeId: String,
    val episodeId: String,
    val animeTitle: String,
    val episodeNumber: Int,
    val coverUrl: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
) {
    val fraction: Float
        get() = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
}
