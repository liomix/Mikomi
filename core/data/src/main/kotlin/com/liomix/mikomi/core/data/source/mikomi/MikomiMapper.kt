package com.liomix.mikomi.core.data.source.mikomi

import com.liomix.mikomi.core.model.Carousel
import com.liomix.mikomi.core.network.mikomi.dto.CarouselDto

/**
 * Mikomi 自有静态资源的 DTO → 领域模型。
 *
 * 字段口径集中在这里：网络层字段变化只改这一处，仓库与页面永远只拿 `core:model`。
 */
fun CarouselDto.toCarousel(): Carousel = Carousel(
    id = id,
    animeId = animeId,
    title = title,
    imageUrl = imageUrl,
    sort = sort,
)
