package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.model.video.VideoStreamPlan

/**
 * 出流唯一入口：按 源 + 线路 + 这一集的地址 拿 [VideoStreamPlan]。
 *
 * 计划是 Native(stream) 就直接播；是 Web 则：
 * - 插件源：调 [beginSniff] 拿会话，挂不可见 WebView 等候选（StreamCandidate → StreamValidator）；
 * - API 源：[beginSniff] 直接返回 WebPage，进显式网页播放，不嗅探。
 */
interface VideoStreamRepository : SniffSessionRepository {

    suspend fun plan(sourceId: String, lineName: String, episodeUrl: String): VideoStreamPlan
}
