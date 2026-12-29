package com.liomix.mikomi.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 首页动漫区的本地缓存行：只放这一段海报墙真正要用的字段与顺序，
 * 不和通用 `AnimeEntity` 混用，首页改版不牵动详情/收藏表。
 *
 * @param id 番剧 ID，也是点进详情的跳转目标
 * @param position 列表展示顺序（0 起，越小越靠前；直接沿用趋势榜返回顺序）
 */
@Entity(tableName = "home_anime_section")
data class HomeAnimeSectionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val coverUrl: String? = null,
    val bannerUrl: String? = null,
    val position: Int = 0,
)
