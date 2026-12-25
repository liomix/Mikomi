package com.liomix.mikomi.core.data.source.video

import com.liomix.mikomi.core.model.video.PlanStep
import com.liomix.mikomi.core.model.video.SourceProbe
import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.model.video.VideoLine
import com.liomix.mikomi.core.model.video.VideoSearchHit
import com.liomix.mikomi.core.model.video.VideoSource
import com.liomix.mikomi.core.model.video.VideoSourceException
import com.liomix.mikomi.core.model.video.VideoStream
import com.liomix.mikomi.core.model.video.VideoStreamPlan

/**
 * 两类源（Plugin / Api）的统一能力契约：Repository 只面向它取源能力，不直接碰规则引擎或 ApiSource。
 *
 * - 失败统一抛 [VideoSourceException]，由上层决定换源还是展示；
 * - [rememberStream] 仅 Plugin 源实现（写会话 hint），Api 源是空操作——嗅探只对 Plugin 触发；
 * - [probe] 只做搜索与选集探测，不为了探测去真拉一次流。
 */
interface VideoSourceGateway {

    suspend fun search(source: VideoSource, keyword: String): List<VideoSearchHit>

    /** 取线路；没有剧集时抛 NoEpisodes */
    suspend fun episodes(source: VideoSource, detailUrl: String): List<VideoLine>

    suspend fun resolve(source: VideoSource, request: StreamRequest): VideoStreamPlan

    /** 出流成功后回写会话 hint：仅 Plugin 源有意义，Api 源不写 */
    suspend fun rememberStream(source: VideoSource, request: StreamRequest, stream: VideoStream) = Unit

    /** 单源探测：搜索 → 第一条命中的详情 → 线路；失败落成 [SourceProbe.Failed] 而不是抛出 */
    suspend fun probe(source: VideoSource, keyword: String): SourceProbe = try {
        val hit = search(source, keyword).firstOrNull()
            ?: throw VideoSourceException(VideoFailureReason.NoResults, source.name)
        val lines = episodes(source, hit.url)
        SourceProbe.Ready(
            sourceId = source.id,
            sourceName = source.name,
            hit = hit,
            lines = lines,
        )
    } catch (e: VideoSourceException) {
        SourceProbe.Failed(
            sourceId = source.id,
            sourceName = source.name,
            reason = e.reason,
            detail = e.detail,
        )
    }
}

/** 把前置步骤（如 hint 验证）接到一份计划的最前面，保持 trace 顺序与不可变模型 */
internal fun VideoStreamPlan.prependSteps(extra: List<PlanStep>): VideoStreamPlan =
    when (this) {
        is VideoStreamPlan.Native -> copy(steps = extra + steps)
        is VideoStreamPlan.Web -> copy(steps = extra + steps)
    }
