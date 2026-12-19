package com.liomix.mikomi.core.network.bangumi.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Next 趋势榜响应：`data` 是按热度降序的条目，`total` 是这份榜单的总数。
 *
 * 每个条目不是裸的 subject，而是 `subject + count`（趋势计数）—— 排序由服务端按 count 等
 * 趋势指标算好，`count` 本身不进领域模型。
 */
@Serializable
data class TrendingSubjectsDto(
    val data: List<TrendingSubjectDto> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class TrendingSubjectDto(
    val subject: TrendingSubjectInfoDto = TrendingSubjectInfoDto(),
    /** 趋势计数（热度），只记录用途，展示顺序已由服务端给出 */
    val count: Int = 0,
)

/**
 * 趋势榜里的条目基础信息。
 *
 * 字段命名是 Next 的口径：中文名是 `nameCN`、标签是 `metaTags`（v0 对应 `name_cn` / `meta_tags`）。
 * 这里只列首页内容区用得到的字段，其余字段靠共享 Json 的 `ignoreUnknownKeys` 跳过。
 */
@Serializable
data class TrendingSubjectInfoDto(
    val id: Int = 0,
    val name: String = "",
    @SerialName("nameCN") val nameCn: String = "",
    val type: Int = 0,
    val images: ImagesDto = ImagesDto(),
    val rating: TrendingRatingDto = TrendingRatingDto(),
    @SerialName("metaTags") val metaTags: List<String> = emptyList(),
)

/** 趋势榜的评分：`score` 与 `total`（票数）够画卡片，`count` 分档数组在这里用不到 */
@Serializable
data class TrendingRatingDto(
    val rank: Int = 0,
    val total: Int = 0,
    val score: Double = 0.0,
)
