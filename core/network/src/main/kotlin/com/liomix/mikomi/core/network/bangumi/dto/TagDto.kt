package com.liomix.mikomi.core.network.bangumi.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** 条目标签与使用人数 */
@Serializable
data class TagDto(
    val name: String = "",
    val count: Int = 0,
)

/**
 * 条目的 infobox 一项：`value` 可能是字符串，也可能是数组（`{v}` / `{k, v}`），
 * 结构不固定所以保留原始 [JsonElement]，映射成领域字段时再按 key 取。
 */
@Serializable
data class InfoboxItemDto(
    val key: String = "",
    val value: JsonElement? = null,
)
