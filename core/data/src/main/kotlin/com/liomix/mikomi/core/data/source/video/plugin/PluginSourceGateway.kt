package com.liomix.mikomi.core.data.source.video.plugin

import com.liomix.mikomi.core.data.source.video.StreamRequest
import com.liomix.mikomi.core.data.source.video.VideoSourceGateway
import com.liomix.mikomi.core.data.source.video.elapsedMillisSince
import com.liomix.mikomi.core.data.source.video.plugin.engine.VideoSourceEngine
import com.liomix.mikomi.core.data.source.video.plugin.local.VideoSourceStore
import com.liomix.mikomi.core.data.source.video.plugin.rule.VideoRuleCache
import com.liomix.mikomi.core.data.source.video.plugin.rule.VideoRuleDocument
import com.liomix.mikomi.core.data.source.video.plugin.stream.PageSession
import com.liomix.mikomi.core.data.source.video.plugin.stream.SearchGate
import com.liomix.mikomi.core.data.source.video.plugin.stream.StreamHintCache
import com.liomix.mikomi.core.data.source.video.plugin.stream.StreamResolverRegistry
import com.liomix.mikomi.core.data.source.video.prependSteps
import com.liomix.mikomi.core.data.source.video.shared.PlaybackHeaders
import com.liomix.mikomi.core.model.video.PlanStep
import com.liomix.mikomi.core.model.video.PlanStepResult
import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.model.video.VideoLine
import com.liomix.mikomi.core.model.video.VideoSearchHit
import com.liomix.mikomi.core.model.video.VideoSource
import com.liomix.mikomi.core.model.video.VideoSourceException
import com.liomix.mikomi.core.model.video.VideoStream
import com.liomix.mikomi.core.model.video.VideoStreamPlan
import com.liomix.mikomi.core.network.video.plugin.PageClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 插件源网关：规则引擎负责搜索 / 选集，站点 resolver 负责这一站的出流链。
 *
 * 出流顺序固定：先验会话 hint（一次 2KB 探测，失败不算错误）→ 交给 engineId 对应的 resolver；
 * resolver 返回 Native 就把这条直链记成会话 hint，返回 Web 则留给网页嗅探。
 */
@Singleton
class PluginSourceGateway @Inject constructor(
    private val store: VideoSourceStore,
    private val ruleCache: VideoRuleCache,
    private val engine: VideoSourceEngine,
    private val resolvers: StreamResolverRegistry,
    private val hintCache: StreamHintCache,
    private val pageClient: PageClient,
) : VideoSourceGateway {

    override suspend fun search(source: VideoSource, keyword: String): List<VideoSearchHit> =
        engine.search(ruleOf(source), keyword)

    override suspend fun episodes(source: VideoSource, detailUrl: String): List<VideoLine> {
        val lines = engine.episodes(ruleOf(source), detailUrl)
        if (lines.isEmpty()) throw VideoSourceException(VideoFailureReason.NoEpisodes, source.name)
        return lines
    }

    override suspend fun resolve(source: VideoSource, request: StreamRequest): VideoStreamPlan {
        val rule = ruleOf(source)
        val gate = try {
            resolvers.resolverFor(rule.engineId) as? SearchGate
        } catch (e: VideoSourceException) {
            null
        }
        val pages = PageSession(pageClient, rule, gate)
        val hintSteps = mutableListOf<PlanStep>()

        val hint = hintCache.get(request.sourceId, request.lineName, request.episodeUrl)
        if (hint == null) {
            hintSteps += PlanStep(STEP_CACHED_DIRECT, PlanStepResult.Skipped, 0L)
        } else {
            val startedAt = System.nanoTime()
            try {
                val stream = pages.probe(hint.url, request.episodeUrl)
                hintSteps += PlanStep(
                    name = STEP_CACHED_DIRECT,
                    result = PlanStepResult.Matched,
                    durationMs = elapsedMillisSince(startedAt),
                    host = PlaybackHeaders.hostOf(hint.url),
                )
                return VideoStreamPlan.Native(stream, hintSteps.toList())
            } catch (e: VideoSourceException) {
                // 地址可能带时效签名 / 换集后 Referer 变了：验证失败不算错误，继续走 resolver
                hintCache.remove(request.sourceId, request.lineName, request.episodeUrl)
                hintSteps += PlanStep(
                    name = STEP_CACHED_DIRECT,
                    result = PlanStepResult.Missed,
                    durationMs = elapsedMillisSince(startedAt),
                    host = PlaybackHeaders.hostOf(hint.url),
                )
            }
        }

        val resolver = resolvers.resolverFor(rule.engineId)
        val plan = resolver.resolve(request, pages).prependSteps(hintSteps)
        if (plan is VideoStreamPlan.Native) {
            hintCache.put(
                sourceId = request.sourceId,
                lineName = request.lineName,
                episodeUrl = request.episodeUrl,
                url = plan.stream.url,
                kind = plan.stream.kind,
            )
        }
        return plan
    }

    override suspend fun rememberStream(source: VideoSource, request: StreamRequest, stream: VideoStream) {
        hintCache.put(
            sourceId = request.sourceId,
            lineName = request.lineName,
            episodeUrl = request.episodeUrl,
            url = stream.url,
            kind = stream.kind,
        )
    }

    /** 取已解析规则：先读缓存，未命中再取快照里的规则原文解析；坏规则统一抛 RuleBroken */
    private suspend fun ruleOf(source: VideoSource): VideoRuleDocument {
        ruleCache.get(source.id)?.let { return it }
        val stored = store.find(source.id)
            ?: throw VideoSourceException(VideoFailureReason.SourceNotFound, source.id)
        val document = VideoRuleDocument.parse(stored.json)
        ruleCache.put(source.id, document)
        return document
    }

    private companion object {
        const val STEP_CACHED_DIRECT = "cachedDirect"
    }
}
