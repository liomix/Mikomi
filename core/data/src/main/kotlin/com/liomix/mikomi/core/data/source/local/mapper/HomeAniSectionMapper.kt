package com.liomix.mikomi.core.data.source.local.mapper

import com.liomix.mikomi.core.database.dao.HomeAniSnapshotRow
import com.liomix.mikomi.core.database.entity.HomeAniSectionEntity
import com.liomix.mikomi.core.model.Anime

/**
 * 首页动漫区：本地缓存实体 ↔ 领域模型。
 *
 * 这一区域只保留海报卡所需字段；领域侧缺失的信息用模型默认值表达，
 * 以后区域新增展示字段时只在这里与实体两侧改，不牵动通用番剧表。
 */
fun HomeAniSectionEntity.toAnime(): Anime = Anime(
    id = id,
    title = title,
    coverUrl = coverUrl,
    bannerUrl = bannerUrl,
)

/** 写缓存时由调用方给出列表下标作为展示顺序 */
fun Anime.toHomeAniSectionEntity(position: Int): HomeAniSectionEntity = HomeAniSectionEntity(
    id = id,
    title = title,
    coverUrl = coverUrl,
    bannerUrl = bannerUrl,
    position = position,
)

/** 快照行 → 领域模型；LEFT JOIN 带来的空行（只有游标没有条目）返回 null */
fun HomeAniSnapshotRow.toAnimeOrNull(): Anime? = id?.let { animeId ->
    Anime(
        id = animeId,
        title = title.orEmpty(),
        coverUrl = coverUrl,
        bannerUrl = bannerUrl,
    )
}
