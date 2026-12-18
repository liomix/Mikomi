package com.liomix.mikomi.core.network.bangumi.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 分页响应信封 */
@Serializable
data class PagedSubjectDto(
    val total: Int = 0,
    val limit: Int = 0,
    val offset: Int = 0,
    val data: List<SubjectDto> = emptyList(),
)

@Serializable
data class PagedEpisodeDto(
    val total: Int = 0,
    val limit: Int = 0,
    val offset: Int = 0,
    val data: List<EpisodeDto> = emptyList(),
)

/**
 * 章节（`GET /v0/episodes` 列表项与 `GET /v0/episodes/{id}` 详情共用）。
 *
 * `sort` / `ep` 是 number（可能是小数，如 12.5 话）；`type`：0 本篇 / 1 特别篇 / 2 OP /
 * 3 ED / 4 预告 / 5 MAD / 6 其他。`duration_seconds` 服务端解析失败时为 0。
 */
@Serializable
data class EpisodeDto(
    val id: Int = 0,
    val type: Int = 0,
    val name: String = "",
    @SerialName("name_cn") val nameCn: String = "",
    val sort: Double = 0.0,
    val ep: Double? = null,
    val airdate: String = "",
    val comment: Int = 0,
    /** 维基人填写的原始时长文本（如 "24m"） */
    val duration: String = "",
    val desc: String = "",
    val disc: Int = 0,
    @SerialName("duration_seconds") val durationSeconds: Int = 0,
    @SerialName("subject_id") val subjectId: Int? = null,
)
