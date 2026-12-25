package com.liomix.mikomi.core.data.source.video.api

import com.liomix.mikomi.core.data.source.video.StreamRequest
import com.liomix.mikomi.core.data.source.video.VideoSourceGateway
import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.model.video.VideoLine
import com.liomix.mikomi.core.model.video.VideoSearchHit
import com.liomix.mikomi.core.model.video.VideoSource
import com.liomix.mikomi.core.model.video.VideoSourceException
import com.liomix.mikomi.core.model.video.VideoStream
import com.liomix.mikomi.core.model.video.VideoStreamPlan
import javax.inject.Inject
import javax.inject.Singleton

/**
 * API 源网关：单例门面，持有 [ApiSourceRegistry]，按 sourceId 找对应服务适配器。
 *
 * 不兜底 Generic：未知 sourceId 或适配器失败直接抛 VideoSourceException，由上层决定是否切源。
 * API 源不写会话 hint（地址每次向服务要），嗅探成功也不会落到这里。
 */
@Singleton
class ApiSourceGateway @Inject constructor(
    private val registry: ApiSourceRegistry,
) : VideoSourceGateway {

    override suspend fun search(source: VideoSource, keyword: String): List<VideoSearchHit> =
        registry.require(source.id).search(keyword)

    override suspend fun episodes(source: VideoSource, detailUrl: String): List<VideoLine> {
        val lines = registry.require(source.id).episodes(detailUrl)
        if (lines.isEmpty()) throw VideoSourceException(VideoFailureReason.NoEpisodes, source.name)
        return lines
    }

    override suspend fun resolve(source: VideoSource, request: StreamRequest): VideoStreamPlan =
        registry.require(source.id).resolve(request)

    /** API 源不写 hint：地址每次由服务返回 */
    override suspend fun rememberStream(source: VideoSource, request: StreamRequest, stream: VideoStream) = Unit
}
