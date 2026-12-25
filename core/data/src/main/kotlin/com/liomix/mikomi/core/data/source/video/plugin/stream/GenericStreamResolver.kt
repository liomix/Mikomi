package com.liomix.mikomi.core.data.source.video.plugin.stream

import com.liomix.mikomi.core.data.source.video.StreamRequest
import com.liomix.mikomi.core.model.video.PlanStep
import com.liomix.mikomi.core.model.video.PlanStepResult
import com.liomix.mikomi.core.model.video.VideoStreamPlan
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 未声明专用引擎的规则（多为用户自装 / 远程规则）：直接把播放页交给 WebView 嗅探。
 * 不尝试静态解析，也不猜站点结构。
 */
@Singleton
class GenericStreamResolver @Inject constructor() : StreamResolver {

    override val engineId: String = GENERIC_ENGINE_ID

    override suspend fun resolve(request: StreamRequest, pages: PageSession): VideoStreamPlan =
        VideoStreamPlan.Web(
            pageUrl = request.episodeUrl,
            userAgent = pages.userAgent,
            reason = "规则未声明专用出流引擎，交给网页嗅探",
            steps = listOf(
                PlanStep(name = "generic", result = PlanStepResult.Skipped, durationMs = 0L),
            ),
        )
}
