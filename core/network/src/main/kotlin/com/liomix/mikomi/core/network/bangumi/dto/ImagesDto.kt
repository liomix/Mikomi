package com.liomix.mikomi.core.network.bangumi.dto

import kotlinx.serialization.Serializable

/** Bangumi 条目图片：同一个封面按用途给了五档，取图时优先大图 */
@Serializable
data class ImagesDto(
    val large: String = "",
    val common: String = "",
    val medium: String = "",
    val small: String = "",
    val grid: String = "",
) {
    /** 按清晰度从高到低取第一张非空图 */
    val best: String
        get() = large.ifBlank { common.ifBlank { medium.ifBlank { small.ifBlank { grid } } } }
}
