package com.liomix.mikomi.core.data.repository.impl

import com.liomix.mikomi.core.data.repository.VideoSourceRepository
import com.liomix.mikomi.core.data.source.video.VideoSourceGateway
import com.liomix.mikomi.core.data.source.video.api.ApiSourceGateway
import com.liomix.mikomi.core.data.source.video.plugin.PluginSourceGateway
import com.liomix.mikomi.core.data.source.video.plugin.local.VideoSourceStore
import com.liomix.mikomi.core.data.source.video.plugin.rule.VideoRuleCache
import com.liomix.mikomi.core.data.source.video.plugin.stream.StreamHintCache
import com.liomix.mikomi.core.model.video.SourceProbe
import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.model.video.VideoLine
import com.liomix.mikomi.core.model.video.VideoSearchHit
import com.liomix.mikomi.core.model.video.VideoSource
import com.liomix.mikomi.core.model.video.VideoSourceException
import com.liomix.mikomi.core.model.video.VideoSourceKind
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

class VideoSourceRepositoryImpl @Inject constructor(
    private val store: VideoSourceStore,
    private val pluginGateway: PluginSourceGateway,
    private val apiGateway: ApiSourceGateway,
    private val ruleCache: VideoRuleCache,
    private val hintCache: StreamHintCache,
) : VideoSourceRepository {

    /**
     * 探源结果的分源会话缓存：归一化关键词 → (sourceId → 该源探测结果)。
     *
     * 按源存而不是按整批存：渐进式探测每完成一个源就能落缓存，抽屉中途关闭也不丢已完成的结果，
     * 再次打开只补测未命中的源；源集合变化时清空。
     */
    private val probeCache = ConcurrentHashMap<String, ConcurrentHashMap<String, SourceProbe>>()

    override fun observeSources(): Flow<List<VideoSource>> = store.observeSources()

    override suspend fun search(sourceId: String, keyword: String): List<VideoSearchHit> {
        val source = requireSource(sourceId)
        return gatewayOf(source).search(source, keyword)
    }

    override suspend fun episodes(sourceId: String, detailUrl: String): List<VideoLine> {
        val source = requireSource(sourceId)
        return gatewayOf(source).episodes(source, detailUrl)
    }

    override fun probeProgress(keyword: String, forceRefresh: Boolean): Flow<List<SourceProbe>> = flow {
        val key = keyword.trim().lowercase()
        val sources = store.allSources().filter { it.enabled }
        if (sources.isEmpty()) {
            emit(emptyList())
            return@flow
        }
        val cache = probeCache.computeIfAbsent(key) { ConcurrentHashMap() }
        if (forceRefresh) cache.clear()

        // 已缓存的源先立即呈现，剩下的按安装顺序限流并发补测
        val results = ConcurrentHashMap<String, SourceProbe>()
        for (source in sources) cache[source.id]?.let { results[source.id] = it }
        fun snapshot(): List<SourceProbe> = sources.mapNotNull { results[it.id] }
        if (results.isNotEmpty()) emit(snapshot())

        val pending = sources.filter { !results.containsKey(it.id) }
        if (pending.isEmpty()) return@flow

        coroutineScope {
            val limiter = Semaphore(PROBE_CONCURRENCY)
            val completed = Channel<SourceProbe>(Channel.UNLIMITED)
            val jobs = pending.map { source ->
                launch {
                    val probe = limiter.withPermit { probeSource(source, keyword) }
                    completed.send(probe)
                }
            }
            launch {
                jobs.joinAll()
                completed.close()
            }
            // 每完成一个源就落缓存并发射一次快照：谁先回来谁先上屏，不等最慢的那个
            for (probe in completed) {
                results[probe.sourceId] = probe
                cache[probe.sourceId] = probe
                emit(snapshot())
            }
        }
    }

    override suspend fun probe(keyword: String, forceRefresh: Boolean): List<SourceProbe> =
        probeProgress(keyword, forceRefresh).last()

    override suspend fun probe(sourceId: String, keyword: String): SourceProbe {
        val source = requireSource(sourceId)
        return probeSource(source, keyword)
    }

    /** 单源探测并兜底超时：卡死的源按 NetworkError 落成 Failed，不拖住整批结果 */
    private suspend fun probeSource(source: VideoSource, keyword: String): SourceProbe =
        withTimeoutOrNull(PROBE_TIMEOUT_MS) { gatewayOf(source).probe(source, keyword) }
            ?: SourceProbe.Failed(
                sourceId = source.id,
                sourceName = source.name,
                reason = VideoFailureReason.NetworkError,
                detail = "timeout",
            )

    override suspend fun setEnabled(sourceId: String, enabled: Boolean) {
        store.setEnabled(sourceId, enabled)
        invalidateCaches(sourceId)
        probeCache.clear()
    }

    override suspend fun delete(sourceId: String) {
        store.delete(sourceId)
        invalidateCaches(sourceId)
        probeCache.clear()
    }

    override suspend fun reorder(sourceIds: List<String>) {
        store.reorder(sourceIds)
        probeCache.clear()
    }

    private suspend fun requireSource(sourceId: String): VideoSource =
        store.find(sourceId)?.source
            ?: throw VideoSourceException(VideoFailureReason.SourceNotFound, sourceId)

    private fun gatewayOf(source: VideoSource): VideoSourceGateway = when (source.kind) {
        VideoSourceKind.Plugin -> pluginGateway
        VideoSourceKind.Api -> apiGateway
    }

    private fun invalidateCaches(sourceId: String) {
        ruleCache.invalidate(sourceId)
        hintCache.invalidate(sourceId)
    }

    private companion object {
        /** 同时在测的源数量：源多时比串行快，又不至于一开抽屉就打爆站点 */
        const val PROBE_CONCURRENCY = 5

        /** 单源探测总时限：搜索 + 选集两步，卡死的源不拖住整批结果 */
        const val PROBE_TIMEOUT_MS = 12_000L
    }
}
