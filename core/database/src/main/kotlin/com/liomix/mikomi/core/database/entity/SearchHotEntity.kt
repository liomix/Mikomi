package com.liomix.mikomi.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 搜索页热搜的本地缓存行：只放热搜卡片要用的字段与顺序，不混进番剧聚合表。
 *
 * @param id 热搜条目自身 ID，用于去重与稳定排序
 * @param category 分类 key（`jp` / `cn`），与远端 JSON 口径一致
 * @param animeId 点击后进入详情页的番剧 ID
 * @param titleArtUrl 透明底标题艺术字地址，没有时为 null
 * @param sort 展示顺序，越小越靠前
 */
@Entity(tableName = "search_hot")
data class SearchHotEntity(
    @PrimaryKey val id: String,
    val category: String,
    val animeId: String,
    val title: String,
    val bannerUrl: String,
    val titleArtUrl: String? = null,
    val sort: Int = 0,
)
