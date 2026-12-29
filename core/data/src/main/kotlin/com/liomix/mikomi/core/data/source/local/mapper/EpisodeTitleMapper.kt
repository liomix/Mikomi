package com.liomix.mikomi.core.data.source.local.mapper

import com.liomix.mikomi.core.database.entity.AnimeEpisodeTitleEntity
import com.liomix.mikomi.core.model.EpisodeTitle

/** 剧集标题缓存行 → 领域模型；查询已按集号升序排好 */
fun AnimeEpisodeTitleEntity.toEpisodeTitle(): EpisodeTitle = EpisodeTitle(
    number = number,
    title = title,
)

/** 领域模型 → 剧集标题缓存行；同一部番剧按集号覆盖 */
fun EpisodeTitle.toAnimeEpisodeTitleEntity(animeId: String): AnimeEpisodeTitleEntity =
    AnimeEpisodeTitleEntity(
        animeId = animeId,
        number = number,
        title = title,
    )
