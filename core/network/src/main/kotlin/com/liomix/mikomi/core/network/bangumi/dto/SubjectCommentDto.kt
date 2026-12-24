package com.liomix.mikomi.core.network.bangumi.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 条目评论（`GET p1/subjects/{id}/comments` 分页响应）。
 *
 * 与主创吐槽不同：番剧评论是平铺的一页短评，没有楼中楼；`total` 是全部评论数（可能上千），
 * 页面靠它决定是否还能翻下一页。
 */
@Serializable
data class SubjectCommentListDto(
    val data: List<SubjectCommentDto> = emptyList(),
    val total: Int = 0,
)

/**
 * 一条番剧评论。
 *
 * 接口实际只给 `updatedAt`（没有 `createdAt`），两个都收、映射时以更新的那个为准；
 * `rate` 是 0~10 的评分（0 = 没打分），当前评论区只展示正文，不展示评分。
 */
@Serializable
data class SubjectCommentDto(
    val id: Int = 0,
    val user: SubjectCommentUserDto? = null,
    val rate: Int = 0,
    val comment: String? = null,
    @SerialName("createdAt") val createdAt: Long = 0L,
    @SerialName("updatedAt") val updatedAt: Long = 0L,
)

/** 评论作者：昵称优先展示，回退用户名 */
@Serializable
data class SubjectCommentUserDto(
    val id: Int = 0,
    val username: String? = null,
    val nickname: String? = null,
    val avatar: CreditsImageDto? = null,
)
