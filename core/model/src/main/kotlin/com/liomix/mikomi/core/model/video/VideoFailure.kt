package com.liomix.mikomi.core.model.video

/**
 * 一次出流失败的**原因**。只给原因，文案由 feature 层映射，数据层不认识多语言。
 *
 * 各源共用这一套：用户看到的都是「搜不到 / 没剧集 / 出不了流」，换一个源不该换一套错误语义；
 * 各源只在 [VideoSourceException.detail] 里写自己的现场细节。
 */
enum class VideoFailureReason {
    /** 规则本身不能用：JSON 坏了、缺字段、XPath 写错 */
    RuleBroken,

    /** 规则声明的 engineId 或 API 源没有对应的内置实现 */
    UnsupportedEngine,

    /** 按 sourceId 找不到已安装的源（已被删除或从未存在） */
    SourceNotFound,

    /** 连不上：DNS、超时、被墙、TLS 失败 */
    NetworkError,

    /** 连上了但状态码不对（403 / 404 / 5xx） */
    HttpError,

    /** 搜索页打得通，但一条都没匹配到 */
    NoResults,

    /** 进了详情页，但找不到剧集 */
    NoEpisodes,

    /** 进了播放页，但拿不到任何可播地址 */
    NoStream,

    /** 找到了地址，但拉不下来（403、防盗链、返回的其实是网页） */
    StreamUnreachable,
}

/**
 * 视频源的统一异常。
 *
 * [detail] 是现场细节（字段名、HTTP 码、脱敏后的计划步骤），给人排查用；
 * 界面只读 [reason]，按它选一句人话。
 */
class VideoSourceException(
    val reason: VideoFailureReason,
    val detail: String? = null,
    cause: Throwable? = null,
) : Exception("Video source failed: $reason${detail?.let { " ($it)" }.orEmpty()}", cause)
