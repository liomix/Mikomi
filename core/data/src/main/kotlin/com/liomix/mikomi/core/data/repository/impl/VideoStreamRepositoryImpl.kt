package com.liomix.mikomi.core.data.repository.impl

import com.liomix.mikomi.core.data.repository.SniffSession
import com.liomix.mikomi.core.data.repository.SniffStart
import com.liomix.mikomi.core.data.repository.VideoStreamRepository
import com.liomix.mikomi.core.data.source.video.StreamRequest
import com.liomix.mikomi.core.data.source.video.VideoSourceGateway
import com.liomix.mikomi.core.data.source.video.api.ApiSourceGateway
import com.liomix.mikomi.core.data.source.video.plugin.PluginSourceGateway
import com.liomix.mikomi.core.data.source.video.plugin.local.VideoSourceStore
import com.liomix.mikomi.core.data.source.video.shared.StreamValidator
import com.liomix.mikomi.core.data.source.video.shared.VideoStreamSniffer
import com.liomix.mikomi.core.model.video.StreamCandidate
import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.model.video.VideoSource
import com.liomix.mikomi.core.model.video.VideoSourceException
import com.liomix.mikomi.core.model.video.VideoSourceKind
import com.liomix.mikomi.core.model.video.VideoStream
import com.liomix.mikomi.core.model.video.VideoStreamPlan
import com.liomix.mikomi.core.network.video.plugin.PageClient
import javax.inject.Inject
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class VideoStreamRepositoryImpl @Inject constructor(
    private val store: VideoSourceStore,
    private val pluginGateway: PluginSourceGateway,
    private val apiGateway: ApiSourceGateway,
    private val pageClient: PageClient,
) : VideoStreamRepository {

    override suspend fun plan(sourceId: String, lineName: String, episodeUrl: String): VideoStreamPlan {
        val source = requireSource(sourceId)
        val request = StreamRequest(sourceId, lineName, episodeUrl)
        return gatewayOf(source).resolve(source, request)
    }

    override suspend fun beginSniff(
        sourceId: String,
        lineName: String,
        episodeUrl: String,
        web: VideoStreamPlan.Web,
    ): SniffStart {
        val source = requireSource(sourceId)
        return when (source.kind) {
            VideoSourceKind.Plugin -> SniffStart.Active(
                PluginSniffSession(
                    source = source,
                    request = StreamRequest(sourceId, lineName, episodeUrl),
                    pageUrl = web.pageUrl,
                    userAgent = web.userAgent,
                    pageClient = pageClient,
                    gateway = pluginGateway,
                ),
            )
            VideoSourceKind.Api -> SniffStart.WebPage(web.pageUrl, web.userAgent, web.reason)
        }
    }

    private suspend fun requireSource(sourceId: String): VideoSource =
        store.find(sourceId)?.source
            ?: throw VideoSourceException(VideoFailureReason.SourceNotFound, sourceId)

    private fun gatewayOf(source: VideoSource): VideoSourceGateway = when (source.kind) {
        VideoSourceKind.Plugin -> pluginGateway
        VideoSourceKind.Api -> apiGateway
    }
}

private class PluginSniffSession(
    private val source: VideoSource,
    private val request: StreamRequest,
    override val pageUrl: String,
    private val userAgent: String,
    private val pageClient: PageClient,
    private val gateway: PluginSourceGateway,
) : SniffSession {

    private val mutex = Mutex()
    private var accepted = false

    override fun mayBeStream(url: String, headers: Map<String, String>): Boolean =
        VideoStreamSniffer.looksLikeVideo(url, headers)

    override suspend fun onCandidate(pageUrl: String, candidate: StreamCandidate): VideoStream? {
        if (pageUrl != this.pageUrl) return null
        val stream = StreamValidator.sniffed(
            candidate = candidate,
            pageUrl = this.pageUrl,
            fallbackUserAgent = userAgent,
            sessionCookie = pageClient.sessionCookieFor(candidate.url),
        ) ?: return null
        val take = mutex.withLock {
            if (accepted) false else {
                accepted = true
                true
            }
        }
        if (!take) return null
        gateway.rememberStream(source, request, stream)
        return stream
    }
}
