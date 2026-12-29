package com.liomix.mikomi.core.model

/**
 * Bangumi 章节的小标题：按本篇集号索引，独立于播放源。
 *
 * 播放源的剧集名往往只有纯数字，展示用的小标题由这里提供；
 * 播放页再按集号与站点集名合并（有 Bangumi 标题优先，没有才退回站点文本）。
 */
data class EpisodeTitle(
    val number: Int,
    val title: String,
)
