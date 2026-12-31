package com.liomix.mikomi.core.network.danmaku.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 弹幕匹配请求 `POST /api/v2/match`。
 *
 * 服务端先按 [fileHash] 精确匹配，未命中再用 [fileName] 模糊搜索；
 * [matchMode] 缺省时按「有 hash 先比 hash、再比文件名」处理，通常不需要显式指定。
 *
 * @param fileName 视频文件名（仅文件名，不含目录）
 * @param fileHash 视频前 16MB 的 MD5（小写十六进制）；没有文件时留空只做文件名匹配
 * @param fileSize 视频文件字节数
 * @param videoDuration 视频时长（秒）
 * @param matchMode 匹配模式：`fileNameOnly` / `hashAndFileName` / `fileNameAndSize` / `hashAndSize`
 */
@Serializable
data class MatchRequestDto(
    val fileName: String,
    val fileHash: String? = null,
    val fileSize: Long? = null,
    val videoDuration: Int? = null,
    val matchMode: String? = null,
)

/** 匹配响应：`isMatched = true` 且 `matches` 只有一条时是精确关联，客户端应直接选中 */
@Serializable
data class MatchResponseDto(
    @SerialName("isMatched") val isMatched: Boolean = false,
    val matches: List<MatchItemDto> = emptyList(),
)

/** 匹配结果项：`episodeId` 是后续取弹幕的唯一键，`shift` 为非 0 时需整体平移弹幕时间（秒） */
@Serializable
data class MatchItemDto(
    val episodeId: Long = 0L,
    val animeId: Long = 0L,
    val animeTitle: String = "",
    val episodeTitle: String = "",
    val type: String = "",
    val typeDescription: String = "",
    val shift: Int = 0,
)

/** 取弹幕响应：`comments` 每条是 `p + m` 的压缩表示，解析交数据层完成 */
@Serializable
data class CommentResponseDto(
    val count: Int = 0,
    val comments: List<CommentDto> = emptyList(),
)

/**
 * 单条弹幕原文。
 *
 * `p` 为逗号分隔的「出现时间(秒,两位小数),模式,颜色,用户ID」：
 * 模式 1 = 滚动、4 = 底部、5 = 顶部；颜色是 `R*256*256 + G*256 + B` 的整数。
 * 这里保持原始字符串不拆，格式容错与映射归数据层。
 */
@Serializable
data class CommentDto(
    val cid: Long = 0L,
    val p: String = "",
    val m: String = "",
)
