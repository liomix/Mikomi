package com.liomix.mikomi.core.data.source.local.mapper

import com.liomix.mikomi.core.database.entity.SearchHotEntity
import com.liomix.mikomi.core.model.SearchHot
import com.liomix.mikomi.core.model.SearchHotCategory

/**
 * 热搜：本地缓存实体 ↔ 领域模型。
 *
 * 分类以 key 存表；读回时未知 key 返回 null（观察侧用 mapNotNull 过滤），
 * 不让脏数据把整页热搜拖崩。
 */
fun SearchHotEntity.toSearchHot(): SearchHot? {
    val parsedCategory = SearchHotCategory.fromKey(category) ?: return null
    return SearchHot(
        id = id,
        category = parsedCategory,
        animeId = animeId,
        title = title,
        bannerUrl = bannerUrl,
        titleArtUrl = titleArtUrl,
        sort = sort,
    )
}

fun SearchHot.toSearchHotEntity(): SearchHotEntity = SearchHotEntity(
    id = id,
    category = category.key,
    animeId = animeId,
    title = title,
    bannerUrl = bannerUrl,
    titleArtUrl = titleArtUrl,
    sort = sort,
)
