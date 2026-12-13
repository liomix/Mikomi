package com.liomix.mikomi.core.network.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AnimeDto(
    val id: String,
    val title: String,
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("banner_url") val bannerUrl: String? = null,
    val synopsis: String? = null,
    val genres: List<String> = emptyList(),
    val status: String? = null,
    val rating: Double? = null,
    @SerialName("total_episodes") val totalEpisodes: Int? = null,
    @SerialName("release_year") val releaseYear: Int? = null,
    val studio: String? = null,
)
