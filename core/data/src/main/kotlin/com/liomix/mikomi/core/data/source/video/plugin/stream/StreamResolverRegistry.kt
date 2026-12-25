package com.liomix.mikomi.core.data.source.video.plugin.stream

import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.model.video.VideoSourceException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * engineId → StreamResolver 的路由表。
 *
 * 规则缺省 engine 或写 `generic` → 通用网页嗅探；显式写了不认识的 engine → UnsupportedEngine，
 * 不静默兜底成网页（配置错误要与预期兜底分开）。
 */
@Singleton
class StreamResolverRegistry @Inject constructor(
    resolvers: Set<@JvmSuppressWildcards StreamResolver>,
) {

    private val byEngine: Map<String, StreamResolver> =
        resolvers.associateBy { it.engineId.lowercase() }

    private val generic: StreamResolver =
        byEngine[GENERIC_ENGINE_ID]
            ?: error("GenericStreamResolver 未注册")

    fun resolverFor(engineId: String): StreamResolver {
        val key = engineId.trim().lowercase()
        if (key.isEmpty() || key == GENERIC_ENGINE_ID) return generic
        return byEngine[key]
            ?: throw VideoSourceException(VideoFailureReason.UnsupportedEngine, "engine=$engineId")
    }
}
