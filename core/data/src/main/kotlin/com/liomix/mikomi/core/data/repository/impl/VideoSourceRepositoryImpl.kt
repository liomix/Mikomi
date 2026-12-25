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
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

class VideoSourceRepositoryImpl @Inject constructor(
    private val store: VideoSourceStore,
    private val pluginGateway: PluginSourceGateway,
    private val apiGateway: ApiSourceGateway,
    private val ruleCache: VideoRuleCache,
    private val hintCache: StreamHintCache,
) : VideoSourceRepository {

    override fun observeSources(): Flow<List<VideoSource>> = store.observeSources()

    override suspend fun search(sourceId: String, keyword: String): List<VideoSearchHit> {
        val source = requireSource(sourceId)
        return gatewayOf(source).search(source, keyword)
    }

    override suspend fun episodes(sourceId: String, detailUrl: String): List<VideoLine> {
        val source = requireSource(sourceId)
        return gatewayOf(source).episodes(source, detailUrl)
    }

    override suspend fun probe(keyword: String): List<SourceProbe> = coroutineScope {
        val sources = store.allSources().filter { it.enabled }
        val limiter = Semaphore(3)
        sources.map { source ->
            async {
                limiter.withPermit { gatewayOf(source).probe(source, keyword) }
            }
        }.awaitAll()
    }

    override suspend fun probe(sourceId: String, keyword: String): SourceProbe {
        val source = requireSource(sourceId)
        return gatewayOf(source).probe(source, keyword)
    }

    override suspend fun setEnabled(sourceId: String, enabled: Boolean) {
        store.setEnabled(sourceId, enabled)
        invalidateCaches(sourceId)
    }

    override suspend fun delete(sourceId: String) {
        store.delete(sourceId)
        invalidateCaches(sourceId)
    }

    override suspend fun reorder(sourceIds: List<String>) {
        store.reorder(sourceIds)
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
}
