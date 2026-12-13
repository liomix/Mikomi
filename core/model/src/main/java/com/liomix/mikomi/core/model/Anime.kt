package com.liomix.mikomi.core.model

/** 番剧聚合根。跨 feature 共享的唯一形态，UI 与数据层都围绕它对齐。 */
data class Anime(
    val id: String,
    val title: String,
    val originalTitle: String? = null,
    val coverUrl: String? = null,
    val bannerUrl: String? = null,
    val synopsis: String? = null,
    val genres: List<String> = emptyList(),
    val status: AnimeStatus = AnimeStatus.Unknown,
    val rating: Double? = null,
    val totalEpisodes: Int? = null,
    val releaseYear: Int? = null,
    val studio: String? = null,
    val isFavorite: Boolean = false,
)

enum class AnimeStatus {
    Airing,
    Finished,
    Upcoming,
    Unknown,
}

val Anime.statusLabel: String
    get() = when (status) {
        AnimeStatus.Airing -> "连载中"
        AnimeStatus.Finished -> "已完结"
        AnimeStatus.Upcoming -> "未播出"
        AnimeStatus.Unknown -> "未知"
    }
