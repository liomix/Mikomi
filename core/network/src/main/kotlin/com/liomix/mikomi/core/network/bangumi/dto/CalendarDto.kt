package com.liomix.mikomi.core.network.bangumi.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `GET /calendar` 每日放送的星期分组 */
@Serializable
data class CalendarDto(
    val weekday: WeekdayDto = WeekdayDto(),
    val items: List<CalendarSubjectDto> = emptyList(),
)

@Serializable
data class WeekdayDto(
    val en: String = "",
    val cn: String = "",
    val ja: String = "",
    val id: Int = 0,
)

/** 每日放送里的条目：旧版条目简要信息，字段比 SubjectDto 少 */
@Serializable
data class CalendarSubjectDto(
    val id: Int = 0,
    val type: Int = 0,
    val name: String = "",
    @SerialName("name_cn") val nameCn: String = "",
    val summary: String = "",
    @SerialName("air_date") val airDate: String = "",
    @SerialName("air_weekday") val airWeekday: Int = 0,
    val images: ImagesDto = ImagesDto(),
    val eps: Int = 0,
    @SerialName("eps_count") val epsCount: Int = 0,
    val rating: RatingDto = RatingDto(),
    val rank: Int = 0,
)
