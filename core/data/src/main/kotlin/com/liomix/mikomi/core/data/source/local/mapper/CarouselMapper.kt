package com.liomix.mikomi.core.data.source.local.mapper

import com.liomix.mikomi.core.database.entity.CarouselEntity
import com.liomix.mikomi.core.model.Carousel

/**
 * 首页轮播：本地缓存实体 ↔ 领域模型。
 *
 * 展示顺序（sort）随业务字段一起存取；刷新时间由核心缓存层单独记录，不进入实体或领域模型。
 */
fun CarouselEntity.toCarousel(): Carousel = Carousel(
    id = id,
    animeId = animeId,
    title = title,
    bannerUrl = bannerUrl,
    sort = sort,
)

fun Carousel.toCarouselEntity(): CarouselEntity = CarouselEntity(
    id = id,
    animeId = animeId,
    title = title,
    bannerUrl = bannerUrl,
    sort = sort,
)
