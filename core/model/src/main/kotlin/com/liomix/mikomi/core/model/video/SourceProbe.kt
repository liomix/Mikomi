package com.liomix.mikomi.core.model.video

/**
 * 单个视频源的一次探测结果（按关键词搜片 → 进详情页取线路）。
 *
 * 用密封类型把「可用 / 失败」两种结局分开，调用方不用去组合可为空的字段。
 */
sealed interface SourceProbe {

    val sourceId: String
    val sourceName: String

    /** 探测成功，至少有一条带剧集的线路。 */
    data class Ready(
        override val sourceId: String,
        override val sourceName: String,
        val hit: VideoSearchHit,
        val lines: List<VideoLine>,
    ) : SourceProbe

    /** 探测失败；[detail] 只给人排查用，界面按 [reason] 选文案。 */
    data class Failed(
        override val sourceId: String,
        override val sourceName: String,
        val reason: VideoFailureReason,
        val detail: String? = null,
    ) : SourceProbe
}
