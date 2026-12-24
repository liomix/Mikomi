package com.liomix.mikomi.core.network.bangumi.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 主创（角色 / 制作人员）的图片：与条目封面不是同一套字段名，单独一份模型。
 *
 * 各档都可能缺省，取图时按清晰度从高到低取第一张非空图。
 */
@Serializable
data class CreditsImageDto(
    val large: String? = null,
    val medium: String? = null,
    val common: String? = null,
    val small: String? = null,
    val grid: String? = null,
) {
    /** 按清晰度从高到低取第一张非空图 */
    val best: String
        get() = listOfNotNull(large, medium, common, small, grid)
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
}

/**
 * 条目角色（`GET /v0/subjects/{id}/characters` 列表项）。
 *
 * 接口直接返回数组；`relation` 是角色关系（主角 / 配角 / 客串），`actors` 是配音演员。
 */
@Serializable
data class SubjectCharacterDto(
    val id: Int = 0,
    val name: String = "",
    val relation: String = "",
    val images: CreditsImageDto? = null,
    val actors: List<CharacterActorDto> = emptyList(),
)

/** 角色的配音演员 */
@Serializable
data class CharacterActorDto(
    val id: Int = 0,
    val name: String = "",
    val images: CreditsImageDto? = null,
)

/**
 * 条目制作人员列表（`GET p1/subjects/{id}/staffs/persons` 响应信封）。
 *
 * 角色来自 v0、制作人员来自 Next，响应结构不同（数组 / `{ data: [...] }`），
 * 所以各自一个 DTO，不在传输层做统一。
 */
@Serializable
data class SubjectStaffListDto(
    val data: List<SubjectStaffDto> = emptyList(),
)

/**
 * 制作人员（Next 接口列表项）。
 *
 * 中文名字段在新旧两版接口中分别叫 `nameCN` / `name_cn`，两个都收；
 * 职位在 `positions` 里，一条人员可能有多个职位，页面只展示第一个。
 */
@Serializable
data class SubjectStaffDto(
    val id: Int = 0,
    val name: String = "",
    @SerialName("nameCN") val nameCn: String? = null,
    @SerialName("name_cn") val nameCnLegacy: String? = null,
    val images: CreditsImageDto? = null,
    val positions: List<StaffPositionDto> = emptyList(),
)

/** 职位条目：外面包一层 `type`，里面是中/英/日多语言名 */
@Serializable
data class StaffPositionDto(
    val type: StaffPositionTypeDto? = null,
)

/** 职位名称：`cn` 中文、`name` 原名（英文或日文） */
@Serializable
data class StaffPositionTypeDto(
    val cn: String? = null,
    val name: String? = null,
)
