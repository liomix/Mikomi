package com.liomix.mikomi.core.database.entity

import androidx.room.Entity

/**
 * Bangumi 剧集小标题缓存行：一部番剧按本篇集号存一条。
 *
 * 标题是静态元数据，独立于播放源（各视频源的集名常为纯数字），
 * 播放页按集号查这里；主键按 `animeId` 打头，订阅某部番剧时走同一条前缀索引。
 */
@Entity(
    tableName = "anime_episode_title",
    primaryKeys = ["animeId", "number"],
)
data class AnimeEpisodeTitleEntity(
    val animeId: String,
    val number: Int,
    val title: String,
)
