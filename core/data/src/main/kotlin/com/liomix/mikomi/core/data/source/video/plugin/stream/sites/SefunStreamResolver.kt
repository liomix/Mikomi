package com.liomix.mikomi.core.data.source.video.plugin.stream.sites

import com.liomix.mikomi.core.data.source.video.StreamRequest
import com.liomix.mikomi.core.data.source.video.elapsedMillisSince
import com.liomix.mikomi.core.data.source.video.plugin.stream.PageSession
import com.liomix.mikomi.core.data.source.video.plugin.stream.StreamResolver
import com.liomix.mikomi.core.data.source.video.shared.PlaybackHeaders
import com.liomix.mikomi.core.data.source.video.shared.VideoStreamSniffer
import com.liomix.mikomi.core.data.source.video.shared.support.HtmlCandidates
import com.liomix.mikomi.core.data.source.video.shared.support.PlayerConfig
import com.liomix.mikomi.core.model.video.PlanStep
import com.liomix.mikomi.core.model.video.PlanStepResult
import com.liomix.mikomi.core.model.video.VideoSourceException
import com.liomix.mikomi.core.model.video.VideoStream
import com.liomix.mikomi.core.model.video.VideoStreamPlan
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 7sefun 自己的出流链（规则 engine = "sefun"）：
 * 1. 解 player_aaaa：base64/urlencode 后要么是媒体地址，要么是下一跳播放页；
 * 2. 下一跳页面再翻静态候选（含 iframe），逐个探；
 * 3. 解不出 / 全失败 → Web 计划交给网页嗅探。
 */
@Singleton
class SefunStreamResolver @Inject constructor() : StreamResolver {

    override val engineId: String = "sefun"

    override suspend fun resolve(request: StreamRequest, pages: PageSession): VideoStreamPlan {
        val steps = mutableListOf<PlanStep>()

        val configStarted = System.nanoTime()
        val decoded = PlayerConfig.decode(pages.html(request.episodeUrl))
        if (decoded == null) {
            steps += PlanStep(STEP_ENCRYPTED_CONFIG, PlanStepResult.Skipped, 0L)
        } else {
            val stream = tryDecoded(decoded, request.episodeUrl, pages)
            steps += PlanStep(
                name = STEP_ENCRYPTED_CONFIG,
                result = if (stream != null) PlanStepResult.Matched else PlanStepResult.Missed,
                durationMs = elapsedMillisSince(configStarted),
                host = PlaybackHeaders.hostOf(stream?.url ?: decoded),
            )
            if (stream != null) return VideoStreamPlan.Native(stream, steps.toList())
        }

        val staticStarted = System.nanoTime()
        val staticStream = tryStaticHtml(request, pages)
        if (staticStream != null) {
            steps += PlanStep(
                name = STEP_STATIC_HTML,
                result = PlanStepResult.Matched,
                durationMs = elapsedMillisSince(staticStarted),
                host = PlaybackHeaders.hostOf(staticStream.url),
            )
            return VideoStreamPlan.Native(staticStream, steps.toList())
        }
        steps += PlanStep(
            name = STEP_STATIC_HTML,
            result = PlanStepResult.Missed,
            durationMs = elapsedMillisSince(staticStarted),
        )

        return VideoStreamPlan.Web(
            pageUrl = request.episodeUrl,
            userAgent = pages.userAgent,
            reason = "7sefun 播放地址由加密链与页面脚本生成，静态解析没有拿到可播流",
            steps = steps.toList(),
        )
    }

    /** 解出的地址：先当媒体流探；探不动就当下一跳页面再翻静态候选 */
    private suspend fun tryDecoded(
        decoded: String,
        episodeUrl: String,
        pages: PageSession,
    ): VideoStream? {
        if (!VideoStreamSniffer.isStaticAsset(decoded) && !VideoStreamSniffer.isAd(decoded)) {
            probeOrNull(pages, decoded, episodeUrl)?.let { return it }
        }
        val nextHtml = runCatching { pages.html(decoded, episodeUrl) }.getOrNull() ?: return null
        val candidates = mutableListOf<Pair<String, String>>(decoded to nextHtml)

        val frameUrl = HtmlCandidates.iframeIn(nextHtml, decoded)
        if (frameUrl != null) {
            runCatching { pages.html(frameUrl, decoded) }.getOrNull()?.let { frameHtml ->
                candidates += frameUrl to frameHtml
            }
        }

        for (candidate in candidates.flatMap { (base, html) -> HtmlCandidates.from(html, base) }
            .distinct()
            .take(HtmlCandidates.MAX_CANDIDATES)) {
            probeOrNull(pages, candidate, candidates.last().first)?.let { return it }
        }
        return null
    }

    /** 顶层播放页的静态候选（含最多两层 iframe） */
    private suspend fun tryStaticHtml(request: StreamRequest, pages: PageSession): VideoStream? {
        val loaded = mutableListOf<Pair<String, String>>()
        loaded += request.episodeUrl to pages.html(request.episodeUrl)

        var depth = 1
        while (depth <= MAX_FRAME_DEPTH) {
            val (pageUrl, html) = loaded.last()
            val frameUrl = HtmlCandidates.iframeIn(html, pageUrl) ?: break
            val frameHtml = runCatching { pages.html(frameUrl, pageUrl) }.getOrNull() ?: break
            loaded += frameUrl to frameHtml
            depth++
        }

        val candidates = loaded
            .flatMap { (base, html) -> HtmlCandidates.from(html, base) }
            .distinct()
            .take(HtmlCandidates.MAX_CANDIDATES)
        if (candidates.isEmpty()) return null

        val referer = loaded.last().first
        for (candidate in candidates) {
            probeOrNull(pages, candidate, referer)?.let { return it }
        }
        return null
    }

    private suspend fun probeOrNull(pages: PageSession, url: String, referer: String?): VideoStream? =
        try {
            pages.probe(url, referer)
        } catch (e: VideoSourceException) {
            null
        }

    private companion object {
        const val STEP_ENCRYPTED_CONFIG = "encryptedConfig"
        const val STEP_STATIC_HTML = "staticHtml"
        const val MAX_FRAME_DEPTH = 2
    }
}
