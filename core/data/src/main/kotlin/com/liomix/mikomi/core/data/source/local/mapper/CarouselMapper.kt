package com.liomix.mikomi.core.data.source.local.mapper

import com.liomix.mikomi.core.database.entity.CarouselEntity
import com.liomix.mikomi.core.model.Carousel

/**
 * 首页轮播：本地缓存实体 ↔ 领域模型。
 *
 * 展示顺序（sort）随业务字段一起存取；缓存写入时间只留在实体，不进入领域模型。
 */
fun CarouselEntity.toCarousel(): Carousel = Carousel(
    id = id,
    animeId = animeId,
    title = title,
    imageUrl = imageUrl,
    sort = sort,
)

fun Carousel.toCarouselEntity(updatedAtEpochMs: Long): CarouselEntity = CarouselEntity(
    id = id,
    animeId = animeId,
    title = title,
    imageUrl = imageUrl,
    sort = sort,
    updatedAtEpochMs = updatedAtEpochMs,
)
