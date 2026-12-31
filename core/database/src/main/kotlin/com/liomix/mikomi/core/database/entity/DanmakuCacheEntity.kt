package com.liomix.mikomi.core.database.entity

import androidx.room.Entity

/**
 * 弹幕缓存行：一部番剧的一集存一行，主键是 `animeId + episodeId`。
 *
 * 缓存的是弹幕正文本身（[content]），换弹幕源或刷新时整行覆盖；[source] 记录正文来自哪个弹幕源，
 * 不同源的解析口径不同、不能混用，换源后据此判断旧缓存是否可用；[fetchedAtEpochMs] 用于 TTL 判新旧。
 */
@Entity(
    tableName = "danmaku_cache",
    primaryKeys = ["animeId", "episodeId"],
)
data class DanmakuCacheEntity(
    val animeId: String,
    val episodeId: String,
    /** 弹幕源标识（如 `dandanplay`） */
    val source: String,
    /** 弹幕正文：源原始格式，由数据层按 [source] 解析 */
    val content: String,
    /** 拉取完成时刻（epoch 毫秒），用于判断缓存是否过期 */
    val fetchedAtEpochMs: Long,
)
