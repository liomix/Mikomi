package com.liomix.mikomi.core.model

/**
 * 详情页「角色 & 主创」里的一条主创条目。
 *
 * 角色与制作人员展示形态相同（头像 + 主名 + 副行 + 角标），只是数据来源不同，
 * 所以在领域层统一成一种元素；两类分别放在 [AnimeCredits] 的两段里，不再用字段标记类别。
 *
 * @param id 角色 / 人物在 Bangumi 的 id
 * @param name 展示名：制作人员优先中文名，角色就是角色名
 * @param subtitle 副行：角色是第一位配音演员，制作人员是原名（与展示名不同时才有）
 * @param role 角色关系（主角 / 配角 / 客串）或职位（导演 / 原作 / 系列构成……）
 * @param avatarUrl 头像图；没有图时为 null，由头像组件走默认图
 */
data class AnimeCredit(
    val id: String,
    val name: String,
    val subtitle: String? = null,
    val role: String = "",
    val avatarUrl: String? = null,
)

/** 详情页的角色与主创两段；本地还没有缓存时两段都是空列表 */
data class AnimeCredits(
    val characters: List<AnimeCredit> = emptyList(),
    val staff: List<AnimeCredit> = emptyList(),
) {
    val isEmpty: Boolean
        get() = characters.isEmpty() && staff.isEmpty()
}

/** 主创类别：本地缓存按类别分段存储与替换（角色 / 制作人员） */
enum class CreditKind {
    Character,
    Staff,
}


/**
 * 主创详情弹层里的资料：点开某张角色 / 主创卡片后展示。
 *
 * 角色与制作人员共用一个模型：弹层形态一样，区别只在数据来自哪个接口。
 *
 * @param name 原名（日文 / 英文）
 * @param localizedName 中文名；与原名相同或没有时为空
 * @param info 基本信息多行文本（生日、出身等）；没有时为空
 * @param summary 简介；没有时为空
 */
data class CreditDetail(
    val id: String,
    val name: String,
    val localizedName: String? = null,
    val avatarUrl: String? = null,
    val info: String? = null,
    val summary: String? = null,
)
