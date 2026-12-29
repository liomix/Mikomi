package com.liomix.mikomi.core.data.source.mikomi

import com.liomix.mikomi.core.model.Carousel
import com.liomix.mikomi.core.model.SearchHot
import com.liomix.mikomi.core.model.SearchHotCategory
import com.liomix.mikomi.core.network.mikomi.dto.CarouselDto
import com.liomix.mikomi.core.network.mikomi.dto.SearchHotDto

/**
 * Mikomi 自有静态资源的 DTO → 领域模型。
 *
 * 字段口径集中在这里：网络层字段变化只改这一处，仓库与页面永远只拿 `core:model`。
 */
fun CarouselDto.toCarousel(): Carousel = Carousel(
    id = id,
    animeId = animeId,
    title = title,
    bannerUrl = this.bannerUrl,
    sort = sort,
)

/**
 * 热搜配置 → 领域模型：分类 key 必须能识别（jp / cn），未知分类返回 null 由仓库丢弃，
 * 不把不认识的值硬塞进某个默认 tab。
 */
fun SearchHotDto.toSearchHot(): SearchHot? {
    val parsedCategory = SearchHotCategory.fromKey(category) ?: return null
    return SearchHot(
        id = id,
        category = parsedCategory,
        animeId = animeId,
        title = title,
        bannerUrl = this.bannerUrl,
        titleArtUrl = titleArtUrl?.takeIf { it.isNotBlank() },
        sort = sort,
    )
}
