package com.liomix.mikomi.core.model

/** 番剧聚合根。跨 feature 共享的唯一形态，UI 与数据层都围绕它对齐。 */
data class Anime(
    val id: String,
    val title: String,
    val originalTitle: String? = null,
    val coverUrl: String? = null,
    val bannerUrl: String? = null,
    val synopsis: String? = null,
    val genres: List<String> = emptyList(),
    val status: AnimeStatus = AnimeStatus.Unknown,
    /** 首播日期，`YYYY-MM-DD`；接口没给或非首播条目时为空，不拿年份冒充 */
    val airDate: String? = null,
    /** 站内排名，未上榜时为 null（接口 rank = 0 视为未上榜） */
    val rank: Int? = null,
    val rating: Double? = null,
    /** 参与评分的人数；未评分/未知时为 null */
    val ratingCount: Int? = null,
    val totalEpisodes: Int? = null,
    val releaseYear: Int? = null,
    val studio: String? = null,
    val isCollected: Boolean = false,
)

enum class AnimeStatus {
    Airing,
    Finished,
    Upcoming,
    Unknown,
}

/** 卡片与详情统一的取图口径：优先竖版封面，缺失或空白时退到宽幅图 */
val Anime.resolvedCoverUrl: String?
    get() = coverUrl?.takeIf { it.isNotBlank() } ?: bannerUrl?.takeIf { it.isNotBlank() }

/** 用番名去视频源搜索时的统一关键词：展示名优先，空白时退回原名 */
val Anime.searchKeyword: String
    get() = title.ifBlank { originalTitle.orEmpty() }

val Anime.statusLabel: String
    get() = when (status) {
        AnimeStatus.Airing -> "连载中"
        AnimeStatus.Finished -> "已完结"
        AnimeStatus.Upcoming -> "未播出"
        AnimeStatus.Unknown -> "未知"
    }
