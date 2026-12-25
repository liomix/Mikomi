package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.model.video.StreamCandidate
import com.liomix.mikomi.core.model.video.VideoStream
import com.liomix.mikomi.core.model.video.VideoStreamPlan

/**
 * 一次 WebView 嗅探会话（仅插件源的 Web 计划使用）。
 *
 * - 只在 [SniffStart.Active] 里拿到；API 源的页面直接是 [SniffStart.WebPage]，不建会话；
 * - 只接受「当前正在加载的那一页」的候选，其他页（如串台 iframe）直接忽略；
 * - accept-once：接受第一条通过校验的候选并返回流，之后同一会话的候选全部忽略，
 *   避免播放已经交给 Media3 后又被后续请求打断。
 */
interface SniffSession {

    /** 正在嗅探的播放页地址 */
    val pageUrl: String

    /** 网络层预筛：明显不是视频的请求（图片 / 脚本等）不往上报，避免每个零件都走一次校验 */
    fun mayBeStream(url: String, headers: Map<String, String>): Boolean

    /**
     * WebView 上报一条原始候选。
     *
     * @param candidatePageUrl 候选来自哪个页面的上下文；与 [pageUrl] 不一致时返回 null
     * @return 通过校验的流（接受一次）；不像视频 / 已接受过 / 页面对不上时返回 null
     */
    suspend fun onCandidate(pageUrl: String, candidate: StreamCandidate): VideoStream?
}

/** [SniffSessionRepository.beginSniff] 的结果 */
sealed interface SniffStart {

    /** 插件源：拿着会话挂不可见 WebView，等候选 */
    data class Active(val session: SniffSession) : SniffStart

    /** 无需嗅探：直接进显式网页播放（API 源给的页面），[reason] 与 Web 计划的 reason 一致 */
    data class WebPage(
        val pageUrl: String,
        val userAgent: String,
        val reason: String,
    ) : SniffStart
}

/**
 * 开启嗅探会话：由数据层按源类型决定是否真的开。
 * 插件源 Web 计划开会话；API 源直接返回 WebPage，不挂一个永远等不到候选的会话。
 */
interface SniffSessionRepository {

    suspend fun beginSniff(
        sourceId: String,
        lineName: String,
        episodeUrl: String,
        web: VideoStreamPlan.Web,
    ): SniffStart
}
