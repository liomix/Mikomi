package com.liomix.mikomi.core.model

/**
 * 首页轮播项：运营位自己的一张小卡（图 + 标题），而不是一部番剧的完整聚合。
 *
 * 点击只进 [animeId] 对应的详情页；[id] 是轮播条目自身的 ID，用于列表 key 与去重，
 * 同一番剧换图重新上线时不会和旧条目混淆。
 */
data class Carousel(
    val id: String,
    val animeId: String,
    val title: String,
    val bannerUrl: String,
    val sort: Int = 0,
)
