package com.liomix.mikomi.core.network.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class EpisodeDto(
    val id: String,
    @SerialName("anime_id") val animeId: String,
    val number: Int,
    val title: String,
    @SerialName("stream_url") val streamUrl: String,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("duration_ms") val durationMs: Long = 0L,
)
