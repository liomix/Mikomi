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
 * 分页接口：默认只给 [SubjectStaffPageSize] 条，`total` 是全部任职记录数（同一人可能有多条）。
 * 角色来自 v0、制作人员来自 Next，响应结构不同（数组 / `{ data, total }`），
 * 所以各自一个 DTO，不在传输层做统一。
 */
@Serializable
data class SubjectStaffListDto(
    val data: List<StaffAssignmentDto> = emptyList(),
    val total: Int = 0,
)

/**
 * 一条制作人员任职记录：`staff` 是人（id / 名字 / 头像），`positions` 是他在本条目担任的职位列表。
 *
 * 接口按「任职记录」返回而不是按人返回：同一个人可能因多集或多职位出现多次，
 * 聚合与去重由数据源按人 id 完成，传输层原样保留。
 */
@Serializable
data class StaffAssignmentDto(
    val staff: SubjectStaffDto = SubjectStaffDto(),
    val positions: List<StaffPositionDto> = emptyList(),
)

/**
 * 制作人员本人。
 *
 * 中文名字段在新旧两版接口中分别叫 `nameCN` / `name_cn`，两个都收；
 * 页面只展示第一个职位，完整职位列表留给以后的人物详情。
 */
@Serializable
data class SubjectStaffDto(
    val id: Int = 0,
    val name: String = "",
    @SerialName("nameCN") val nameCn: String? = null,
    @SerialName("name_cn") val nameCnLegacy: String? = null,
    val images: CreditsImageDto? = null,
)

/** 职位条目：外面包一层 `type`，里面是中 / 英 / 日多语言名 */
@Serializable
data class StaffPositionDto(
    val type: StaffPositionTypeDto? = null,
)

/** 职位名称：`cn` 中文、`en` 英文、`name` 原名 */
@Serializable
data class StaffPositionTypeDto(
    val cn: String? = null,
    val en: String? = null,
    val name: String? = null,
)


/**
 * 主创详情（`GET p1/characters/{id}` 与 `GET p1/persons/{id}` 共用）。
 *
 * 两个接口字段大体一致（角色有 `info`，人物有 `infobox`），未知字段会被共享 Json 忽略，
 * 共用一个 DTO 让「列表点进去」只有一种映射口径。
 */
@Serializable
data class CreditDetailDto(
    val id: Int = 0,
    val name: String = "",
    @SerialName("nameCN") val nameCn: String? = null,
    @SerialName("name_cn") val nameCnLegacy: String? = null,
    val images: CreditsImageDto? = null,
    val summary: String? = null,
    val info: String? = null,
)

/** 主创吐槽的一条；[replies] 递归嵌套楼中楼 */
@Serializable
data class CreditCommentDto(
    val id: Int = 0,
    val user: CreditCommentUserDto? = null,
    val content: String? = null,
    @SerialName("createdAt") val createdAt: Long = 0L,
    val replies: List<CreditCommentDto> = emptyList(),
)

/** 吐槽作者：昵称优先展示，回退用户名 */
@Serializable
data class CreditCommentUserDto(
    val id: Int = 0,
    val username: String? = null,
    val nickname: String? = null,
    val avatar: CreditsImageDto? = null,
)
