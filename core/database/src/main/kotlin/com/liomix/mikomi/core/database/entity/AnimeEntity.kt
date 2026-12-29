package com.liomix.mikomi.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "anime")
data class AnimeEntity(
    @PrimaryKey val id: String,
    val title: String,
    val originalTitle: String? = null,
    val coverUrl: String? = null,
    val bannerUrl: String? = null,
    val synopsis: String? = null,
    val genres: List<String> = emptyList(),
    val status: String = "unknown",
    val rating: Double? = null,
    /** 参与评分的人数；详情摘要「xxx 人评分」用 */
    val ratingCount: Int? = null,
    val totalEpisodes: Int? = null,
    val releaseYear: Int? = null,
    val studio: String? = null,
    val isTrending: Boolean = false,
    val isCollected: Boolean = false,
    /** 收藏时间，用于收藏列表按最近收藏在前排序；未收藏或旧数据为 0 */
    @ColumnInfo(defaultValue = "0")
    val collectedAtEpochMs: Long = 0L,
    /** 首播日期，`YYYY-MM-DD`；详情头部摘要展示 */
    val airDate: String? = null,
    /** 站内排名；0/空表示未上榜 */
    val rank: Int? = null,
)
