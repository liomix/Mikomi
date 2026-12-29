package com.liomix.mikomi.core.network.mikomi.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 首页轮播响应（`carousel/carousel.json`）。
 *
 * 根字段是资源名 `carousels`；字段带默认值，静态 JSON 省略可选字段也不会解析失败。
 */
@Serializable
data class CarouselListDto(
    val carousels: List<CarouselDto> = emptyList(),
)

/**
 * 单张轮播：图 + 标题 + 跳转的番剧。
 *
 * 点击只进该番剧详情页，所以只有 [animeId] 一个跳转目标；
 * [startsAt] / [endsAt] 为可选投放窗口（ISO-8601），当前静态 JSON 未使用时留空。
 */
@Serializable
data class CarouselDto(
    val id: String = "",
    val animeId: String = "",
    val title: String = "",
    @SerialName("imageUrl")
    val bannerUrl: String = "",
    val sort: Int = 0,
    val startsAt: String? = null,
    val endsAt: String? = null,
)
