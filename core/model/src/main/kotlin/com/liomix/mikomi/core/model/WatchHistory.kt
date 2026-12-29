package com.liomix.mikomi.core.model

/**
 * 一条观看记录：个人页「历史」列表的展示单元，也是点击续播的入口。
 *
 * 同一部番剧只保留最近观看的那一集（按 animeId 覆盖），列表按 [updatedAtEpochMs] 倒序。
 * [sourceId] / [lineName] 记录上次播放的视频源与线路，点击历史直接回到同一源同一线路；
 * [sourceName] 是展示用的源名（可能为空，展示时给兜底文案）。
 */
data class WatchHistory(
    val animeId: String,
    val episodeId: String,
    val animeTitle: String,
    val episodeNumber: Int,
    /** 当前集的小标题（Bangumi 小标题优先，缺失时回退站点集名；纯集号会过滤为空） */
    val episodeTitle: String = "",
    val coverUrl: String? = null,
    /** 视频源 id（播放页据此定位同一源）；旧数据可能为空 */
    val sourceId: String = "",
    val sourceName: String = "",
    /** 上次播放时用的线路名（如「线路1」），与 [sourceName] 一起展示为「源-线路」 */
    val lineName: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
) {
    /** 看到全片的百分之几；总时长未知时为 0 */
    val fraction: Float
        get() = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
}
