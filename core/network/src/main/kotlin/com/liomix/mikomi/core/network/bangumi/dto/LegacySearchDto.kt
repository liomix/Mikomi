package com.liomix.mikomi.core.network.bangumi.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Bangumi 旧版搜索响应（`GET /search/subject/{keyword}`）。
 *
 * v0 的 `POST /v0/search/subjects` 只做整词匹配（搜「锯人」只出 1 条），
 * 旧接口按标题包含关系召回全部候选（搜「锯人」能列出「链锯人」系列），
 * 输入建议需要的就是这份召回，再在本地按相邻子串过滤。
 */
@Serializable
data class LegacySearchDto(
    val results: Int = 0,
    val list: List<LegacySubjectDto> = emptyList(),
)

/** 旧版搜索的单条结果：建议只需要 id 与两种标题 */
@Serializable
data class LegacySubjectDto(
    val id: Int = 0,
    val name: String = "",
    @SerialName("name_cn") val nameCn: String = "",
)
