package com.liomix.mikomi.core.network.bangumi.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Bangumi 条目完整模型（`GET /v0/subjects/{subject_id}` 与搜索结果条目）。
 *
 * 字段带默认值：接口会省略部分可选字段，`coerceInputValues` 会把 null 收敛回默认值，
 * 上游加字段也不会炸（共享 Json 开了 `ignoreUnknownKeys`）。
 *
 * @param type 1 书籍 / 2 动画 / 3 音乐 / 4 游戏 / 6 三次元
 */
@Serializable
data class SubjectDto(
    val id: Int = 0,
    val type: Int = 0,
    val name: String = "",
    @SerialName("name_cn") val nameCn: String = "",
    val summary: String = "",
    val series: Boolean = false,
    val nsfw: Boolean = false,
    val locked: Boolean = false,
    /** 放送开始日期，`YYYY-MM-DD` */
    val date: String? = null,
    val platform: String = "",
    val images: ImagesDto = ImagesDto(),
    val infobox: List<InfoboxItemDto> = emptyList(),
    val volumes: Int = 0,
    val eps: Int = 0,
    @SerialName("total_episodes") val totalEpisodes: Int = 0,
    val rating: RatingDto = RatingDto(),
    @SerialName("meta_tags") val metaTags: List<String> = emptyList(),
    /** wish / collect / doing / on_hold / dropped 的人数 */
    val collection: Map<String, Int> = emptyMap(),
    val tags: List<TagDto> = emptyList(),
)
