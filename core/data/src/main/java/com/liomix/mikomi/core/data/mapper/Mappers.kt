package com.liomix.mikomi.core.data.mapper

import com.liomix.mikomi.core.database.entity.AnimeEntity
import com.liomix.mikomi.core.database.entity.EpisodeEntity
import com.liomix.mikomi.core.database.entity.WatchProgressEntity
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.AnimeStatus
import com.liomix.mikomi.core.model.Episode
import com.liomix.mikomi.core.model.WatchProgress
import com.liomix.mikomi.core.network.model.AnimeDto
import com.liomix.mikomi.core.network.model.EpisodeDto

/**
 * 映射集中在一个文件里：跨层转换只在一处发生，
 * 任何字段改名都会立刻在这里暴露，而不是散落到各个 feature。
 */
fun AnimeEntity.toModel(): Anime = Anime(
    id = id,
    title = title,
    originalTitle = originalTitle,
    coverUrl = coverUrl,
    bannerUrl = bannerUrl,
    synopsis = synopsis,
    genres = genres,
    status = when (status) {
        "airing" -> AnimeStatus.Airing
        "finished" -> AnimeStatus.Finished
        "upcoming" -> AnimeStatus.Upcoming
        else -> AnimeStatus.Unknown
    },
    rating = rating,
    totalEpisodes = totalEpisodes,
    releaseYear = releaseYear,
    studio = studio,
    isFavorite = isFavorite,
)

fun AnimeDto.toEntity(isTrending: Boolean = false): AnimeEntity = AnimeEntity(
    id = id,
    title = title,
    originalTitle = originalTitle,
    coverUrl = coverUrl,
    bannerUrl = bannerUrl,
    synopsis = synopsis,
    genres = genres,
    status = when (status?.lowercase()) {
        "airing" -> "airing"
        "finished", "completed" -> "finished"
        "upcoming" -> "upcoming"
        else -> "unknown"
    },
    rating = rating,
    totalEpisodes = totalEpisodes,
    releaseYear = releaseYear,
    studio = studio,
    isTrending = isTrending,
)

fun EpisodeEntity.toModel(): Episode = Episode(
    id = id,
    animeId = animeId,
    number = number,
    title = title,
    streamUrl = streamUrl,
    thumbnailUrl = thumbnailUrl,
    durationMs = durationMs,
)

fun EpisodeDto.toEntity(): EpisodeEntity = EpisodeEntity(
    id = id,
    animeId = animeId,
    number = number,
    title = title,
    streamUrl = streamUrl,
    thumbnailUrl = thumbnailUrl,
    durationMs = durationMs,
)

fun WatchProgressEntity.toModel(): WatchProgress = WatchProgress(
    animeId = animeId,
    episodeId = episodeId,
    animeTitle = animeTitle,
    episodeNumber = episodeNumber,
    coverUrl = coverUrl,
    positionMs = positionMs,
    durationMs = durationMs,
    updatedAtEpochMs = updatedAtEpochMs,
)
