package com.liomix.mikomi.core.network.bangumi.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * `POST /v0/search/subjects` 的请求体。
 *
 * 条件之间是「且」，同一字段多值之间通常是「或」（见各字段注释）。
 * 不传的字段保持 null，共享 Json 的 `explicitNulls = false` 会把它们从请求体里省略。
 *
 * @param keyword 关键词，必填
 * @param sort 排序：match（默认）/ heat（收藏人数）/ rank（排名）/ score（评分）
 * @param filter 筛选条件
 */
@Serializable
data class SubjectSearchDto(
    val keyword: String,
    val sort: SearchSort = SearchSort.Match,
    val filter: SubjectFilterDto? = null,
)

@Serializable
enum class SearchSort {
    @SerialName("match") Match,
    @SerialName("heat") Heat,
    @SerialName("rank") Rank,
    @SerialName("score") Score,
}

@Serializable
data class SubjectFilterDto(
    /** 条目类型，多值为「或」 */
    val type: List<Int>? = null,
    /** 公共标签，多值为「且」，可用 `-` 排除 */
    @SerialName("meta_tags") val metaTags: List<String>? = null,
    /** 标签，多值为「且」 */
    val tag: List<String>? = null,
    /** 播出/发售日期，`YYYY-MM-DD` 或比较表达式，如 `>=2020-07-01` */
    @SerialName("air_date") val airDate: List<String>? = null,
    /** 评分，如 `>=6` */
    val rating: List<String>? = null,
    /** 评分人数 */
    @SerialName("rating_count") val ratingCount: List<String>? = null,
    /** 排名 */
    val rank: List<String>? = null,
    /** true 只返回 R18，false 只返回非 R18，null 由接口默认行为决定 */
    val nsfw: Boolean? = null,
)
