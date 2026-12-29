package com.liomix.mikomi.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 首页轮播的本地缓存行：运营位的图 + 标题 + 跳转目标，独立于番剧聚合。
 *
 * @param id 轮播条目自身 ID，用于去重与稳定排序
 * @param animeId 点击后进入详情页的番剧 ID
 * @param sort 展示顺序，越小越靠前
 */
@Entity(tableName = "carousel")
data class CarouselEntity(
    @PrimaryKey val id: String,
    val animeId: String,
    val title: String,
    val bannerUrl: String,
    val sort: Int = 0,
)
