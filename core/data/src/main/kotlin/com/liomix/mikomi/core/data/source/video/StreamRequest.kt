package com.liomix.mikomi.core.data.source.video

/**
 * 一次出流请求：哪条线路、哪一集。
 *
 * @param sourceId 已安装源 id（两类源共用；不拿用户可改的 name 当键）
 * @param lineName 线路名（`线路1`…），与 episodeUrl 一起定位会话 hint
 * @param episodeUrl 这一集的播放页地址
 */
data class StreamRequest(
    val sourceId: String,
    val lineName: String,
    val episodeUrl: String,
)

/** 计时用的毫秒数，只服务于 PlanStep 的耗时字段 */
internal fun elapsedMillisSince(startNanos: Long): Long =
    (System.nanoTime() - startNanos) / 1_000_000L
