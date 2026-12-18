package com.liomix.mikomi.core.network.bangumi.dto

import kotlinx.serialization.Serializable

/** 评分与排名；`count` 是 1~10 各档评分人数（键为字符串） */
@Serializable
data class RatingDto(
    val rank: Int = 0,
    val total: Int = 0,
    val count: Map<String, Int> = emptyMap(),
    val score: Double = 0.0,
)
