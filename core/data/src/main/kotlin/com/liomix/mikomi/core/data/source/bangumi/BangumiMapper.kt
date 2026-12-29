package com.liomix.mikomi.core.data.source.bangumi

import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.AnimeCredit
import com.liomix.mikomi.core.model.Comment
import com.liomix.mikomi.core.model.CreditDetail
import com.liomix.mikomi.core.model.EpisodeTitle
import com.liomix.mikomi.core.model.AnimeStatus
import com.liomix.mikomi.core.network.bangumi.dto.CreditCommentDto
import com.liomix.mikomi.core.network.bangumi.dto.CreditDetailDto
import com.liomix.mikomi.core.network.bangumi.dto.EpisodeDto
import com.liomix.mikomi.core.network.bangumi.dto.SubjectCharacterDto
import com.liomix.mikomi.core.network.bangumi.dto.SubjectCommentDto
import com.liomix.mikomi.core.network.bangumi.dto.SubjectDto
import com.liomix.mikomi.core.network.bangumi.dto.StaffAssignmentDto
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
        synopsis = extractChineseSummary(summary),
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
        ratingCount = rating.total.takeIf { it > 0 },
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
        ratingCount = rating.total.takeIf { it > 0 },
    )
}

/**
 * 角色 → 领域主创：角色名作主名，第一位配音演员作副行，关系（主角 / 配角）作角标。
 *
 * 角色接口没有中文名，主名就用原名；多语种配音只取第一位，卡片一行只放得下一个名字。
 */
fun SubjectCharacterDto.toCredit(): AnimeCredit = AnimeCredit(
    id = id.toString(),
    name = name,
    subtitle = actors.firstOrNull()?.name?.takeIf { it.isNotBlank() },
    role = relation,
    avatarUrl = images?.best?.takeIf { it.isNotBlank() },
)

/**
 * 制作人员任职记录 → 领域主创：取记录里的 `staff` 作人名与头像，中文名优先作主名，
 * 原名与主名不同时作副行，职位取第一个（一个人可能身兼多职，卡片角标只放一个）。
 *
 * id 缺失的脏数据丢弃：否则所有坏记录都会落到同一个 id 上被缓存主键合并成一条。
 */
fun StaffAssignmentDto.toCredit(): AnimeCredit? {
    val person = staff
    if (person.id <= 0) return null
    val displayName = person.nameCn.orEmpty().trim()
        .ifBlank { person.nameCnLegacy.orEmpty().trim() }
        .ifBlank { person.name }
    val position = positions.firstOrNull()?.type
        ?.let { type ->
            type.cn?.takeIf { it.isNotBlank() }
                ?: type.en?.takeIf { it.isNotBlank() }
                ?: type.name.orEmpty()
        }
        .orEmpty()
    return AnimeCredit(
        id = person.id.toString(),
        name = displayName,
        subtitle = person.name.takeIf { it.isNotBlank() && it != displayName },
        role = position,
        avatarUrl = person.images?.best?.takeIf { it.isNotBlank() },
    )
}

/**
 * 主创详情 → 领域模型：原名作主名，中文名与原名不同时保留为 [CreditDetail.localizedName]，
 * 页面据此决定主副标题，不在这里扔信息。
 */
fun CreditDetailDto.toCreditDetail(): CreditDetail {
    val chinese = nameCn.orEmpty().trim().ifBlank { nameCnLegacy.orEmpty().trim() }
    val primaryName = name.ifBlank { chinese }
    return CreditDetail(
        id = id.toString(),
        name = primaryName,
        localizedName = chinese.takeIf { it.isNotBlank() && it != primaryName },
        avatarUrl = images?.best?.takeIf { it.isNotBlank() },
        info = info?.trim()?.takeIf { it.isNotBlank() },
        summary = summary?.trim()?.takeIf { it.isNotBlank() },
    )
}

/**
 * 吐槽 → 领域模型：昵称优先作作者名（用户名多是登录名），头像取中档省流量，递归映射楼中楼。
 * 没有作者信息的脏数据直接丢弃。
 */
fun CreditCommentDto.toComment(): Comment? {
    val author = user ?: return null
    val avatar = author.avatar
    return Comment(
        id = id.toString(),
        authorName = author.nickname?.takeIf { it.isNotBlank() } ?: author.username.orEmpty(),
        authorAvatarUrl = avatar?.medium?.takeIf { it.isNotBlank() }
            ?: avatar?.best?.takeIf { it.isNotBlank() },
        content = content.orEmpty().trim(),
        createdAtSeconds = createdAt,
        replies = replies.mapNotNull { it.toComment() },
    )
}

/**
 * 番剧评论 → 领域 [Comment]：只保留有正文的评论（纯评分没有正文，当前评论区不展示评分），
 * 时间取 `updatedAt`（Next 接口不返回 `createdAt`），头像取中档省流量。
 */
fun SubjectCommentDto.toComment(): Comment? {
    val author = user ?: return null
    val text = comment.orEmpty().trim()
    if (text.isEmpty()) return null
    val avatar = author.avatar
    return Comment(
        id = id.toString(),
        authorName = author.nickname?.takeIf { it.isNotBlank() } ?: author.username.orEmpty(),
        authorAvatarUrl = avatar?.medium?.takeIf { it.isNotBlank() }
            ?: avatar?.best?.takeIf { it.isNotBlank() },
        content = text,
        createdAtSeconds = updatedAt.takeIf { it > 0L } ?: createdAt,
        replies = emptyList(),
    )
}

/**
 * 章节 → 剧集小标题：只收本篇整集（优先 `ep`，缺失时用 `sort`），小数集号与空标题跳过；
 * 标题中文优先，没有中文名时退回原名。
 */
fun EpisodeDto.toEpisodeTitle(): EpisodeTitle? {
    val rawNumber = ep ?: sort
    if (rawNumber <= 0.0 || rawNumber % 1.0 != 0.0) return null
    val displayTitle = nameCn.trim().ifBlank { name.trim() }
    if (displayTitle.isEmpty()) return null
    return EpisodeTitle(number = rawNumber.toInt(), title = displayTitle)
}

/**
 * 只排除 `[简介原文]` 及其后面的日文原文，保留前面的中文简介。
 *
 * Bangumi 的 `summary` 常见形态是「中文简介 + `[简介原文]` + 日文原文」，
 * 展示时整段只留标记之前的内容；截完为空就返回 `null`，让页面走「暂无简介」。
 */
internal fun extractChineseSummary(text: String): String? =
    text.substringBefore(ORIGINAL_MARKER).trim().takeIf { it.isNotEmpty() }

/** 原文标记：标记之后是日文原文，展示时整段不要。 */
private const val ORIGINAL_MARKER = "[简介原文]"
