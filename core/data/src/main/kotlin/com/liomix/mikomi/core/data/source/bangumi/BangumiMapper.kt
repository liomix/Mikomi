package com.liomix.mikomi.core.data.source.bangumi

import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.AnimeStatus
import com.liomix.mikomi.core.network.bangumi.dto.SubjectDto
import com.liomix.mikomi.core.network.bangumi.dto.TrendingSubjectInfoDto

/**
 * Bangumi DTO → 领域模型。
 *
 * 数据源的字段口径都在这里收口（`name_cn` 优先做中文标题、多尺寸封面选哪一档、
 * 评分/话数为 0 时视为未知），仓库与页面永远只拿 `core:model`。
 */
fun SubjectDto.toAnime(): Anime {
    // 中文标题优先；没有中文名时退回原名，避免卡片空着
    val displayTitle = nameCn.ifBlank { name }
    return Anime(
        id = id.toString(),
        title = displayTitle,
        // 原名与展示标题相同时不再重复带一份（「原名」字段留给确实不同的情况）
        originalTitle = name.takeIf { it.isNotBlank() && it != displayTitle },
        // 列表卡片用 common 这一档；没有时退回最高清的大图
        coverUrl = images.common.ifBlank { images.best }.ifBlank { null },
        // 轮播整屏铺图要大图；五档全空时不给 URL，交组件走兜底图
        bannerUrl = images.best.ifBlank { null },
        synopsis = summary.ifBlank { null },
        // 官方公共标签优先；没有时退回用户标签名，去重保序
        genres = (metaTags.ifEmpty { tags.map { it.name } }).distinct(),
        // Bangumi 条目接口没有「连载中 / 已完结」字段，这里如实标未知，不靠日期猜
        status = AnimeStatus.Unknown,
        // 详情头部的首播日期用接口原始日期，不裁成只有年份
        airDate = date?.takeIf { it.isNotBlank() },
        // 未上榜 rank 为 0，映射回「无排名」
        rank = rating.rank.takeIf { it > 0 },
        // 未评分条目 score 为 0，映射回「无评分」
        rating = rating.score.takeIf { it > 0.0 },
        totalEpisodes = totalEpisodes.takeIf { it > 0 },
        releaseYear = date?.take(4)?.toIntOrNull(),
        studio = null,
    )
}

/**
 * 趋势榜条目 → 领域模型。
 *
 * 字段口径与 v0 映射一致：`nameCN` 优先做显示标题、`common` 档封面（没有退回最高清）、
 * 空字段映射成 `null` 而不是空串；没有摘要/连载状态/年份的字段留默认值，不猜。
 */
fun TrendingSubjectInfoDto.toAnime(): Anime {
    val displayTitle = nameCn.ifBlank { name }
    return Anime(
        id = id.toString(),
        title = displayTitle,
        originalTitle = name.takeIf { it.isNotBlank() && it != displayTitle },
        coverUrl = images.common.ifBlank { images.best }.ifBlank { null },
        bannerUrl = images.best.ifBlank { null },
        genres = metaTags.distinct(),
        status = AnimeStatus.Unknown,
        rank = rating.rank.takeIf { it > 0 },
        rating = rating.score.takeIf { it > 0.0 },
    )
}
