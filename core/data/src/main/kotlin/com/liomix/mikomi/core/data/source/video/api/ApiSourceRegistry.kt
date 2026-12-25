package com.liomix.mikomi.core.data.source.video.api

import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.model.video.VideoSourceException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 内置 API 源路由表：key 是稳定的 sourceId（与 VideoSource.id 一致）。
 * 找不到适配器时明确抛 UnsupportedEngine，不静默兜底。
 */
@Singleton
class ApiSourceRegistry @Inject constructor(
    sources: Set<@JvmSuppressWildcards ApiSource>,
) {

    private val bySourceId = sources.associateBy { it.sourceId }

    fun require(sourceId: String): ApiSource =
        bySourceId[sourceId]
            ?: throw VideoSourceException(VideoFailureReason.UnsupportedEngine, "apiSource=$sourceId")
}
