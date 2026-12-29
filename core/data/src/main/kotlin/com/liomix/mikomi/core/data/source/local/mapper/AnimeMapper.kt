package com.liomix.mikomi.core.data.source.local.mapper

import com.liomix.mikomi.core.database.entity.AnimeEntity
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.AnimeStatus

/** 番剧缓存行 → 领域模型；状态字符串不认识时按未知处理，不阻断详情展示 */
fun AnimeEntity.toAnime(): Anime = Anime(
    id = id,
    title = title,
    originalTitle = originalTitle,
    coverUrl = coverUrl,
    bannerUrl = bannerUrl,
    synopsis = synopsis,
    genres = genres,
    status = AnimeStatus.entries.firstOrNull { it.name.equals(status, ignoreCase = true) }
        ?: AnimeStatus.Unknown,
    airDate = airDate,
    rank = rank,
    rating = rating,
    ratingCount = ratingCount,
    totalEpisodes = totalEpisodes,
    releaseYear = releaseYear,
    studio = studio,
    isCollected = isCollected,
)

/** 领域模型 → 番剧缓存行；首页标记、收藏标记与收藏时间是用户/页面状态，由调用方按已有行保留 */
fun Anime.toAnimeEntity(
    isTrending: Boolean = false,
    isCollected: Boolean = this.isCollected,
    collectedAtEpochMs: Long = 0L,
): AnimeEntity = AnimeEntity(
    id = id,
    title = title,
    originalTitle = originalTitle,
    coverUrl = coverUrl,
    bannerUrl = bannerUrl,
    synopsis = synopsis,
    genres = genres,
    status = status.name,
    rating = rating,
    ratingCount = ratingCount,
    totalEpisodes = totalEpisodes,
    releaseYear = releaseYear,
    studio = studio,
    isTrending = isTrending,
    isCollected = isCollected,
    collectedAtEpochMs = collectedAtEpochMs,
    airDate = airDate,
    rank = rank,
)
