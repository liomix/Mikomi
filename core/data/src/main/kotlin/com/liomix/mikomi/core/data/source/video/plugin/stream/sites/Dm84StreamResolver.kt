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
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import javax.inject.Singleton

/**
 * DM84 自己的出流链（规则 engine = "dm84"）：
 * 1. 抓播放页（含最多两层 iframe）→ 静态候选逐个探；
 * 2. 解 player_aaaa：媒体地址直接探，下一跳页面再翻候选；
 * 3. DM84 现用播放器（hhjx iframe）：读页面内 `__HHJX_BOOTSTRAP__`，POST `/api/parse` 取直链再探；
 * 4. 都不行 → Web 计划交给网页嗅探。
 */
@Singleton
class Dm84StreamResolver @Inject constructor() : StreamResolver {

    override val engineId: String = "dm84"

    override suspend fun resolve(request: StreamRequest, pages: PageSession): VideoStreamPlan {
        val steps = mutableListOf<PlanStep>()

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

        val configStarted = System.nanoTime()
        val decoded = PlayerConfig.decode(pages.html(request.episodeUrl))
        if (decoded == null) {
            steps += PlanStep(STEP_ENCRYPTED_CONFIG, PlanStepResult.Skipped, 0L)
        } else {
            val encryptedStream = tryEncryptedConfig(decoded, request.episodeUrl, pages)
            steps += PlanStep(
                name = STEP_ENCRYPTED_CONFIG,
                result = if (encryptedStream != null) PlanStepResult.Matched else PlanStepResult.Missed,
                durationMs = elapsedMillisSince(configStarted),
                host = PlaybackHeaders.hostOf(encryptedStream?.url ?: decoded),
            )
            if (encryptedStream != null) {
                return VideoStreamPlan.Native(encryptedStream, steps.toList())
            }
        }

        val hhjxStarted = System.nanoTime()
        val hhjxStream = tryHhjxParse(request, pages)
        if (hhjxStream != null) {
            steps += PlanStep(
                name = STEP_HHJX_API,
                result = PlanStepResult.Matched,
                durationMs = elapsedMillisSince(hhjxStarted),
                host = PlaybackHeaders.hostOf(hhjxStream.url),
            )
            return VideoStreamPlan.Native(hhjxStream, steps.toList())
        }
        steps += PlanStep(
            name = STEP_HHJX_API,
            result = PlanStepResult.Missed,
            durationMs = elapsedMillisSince(hhjxStarted),
        )

        return VideoStreamPlan.Web(
            pageUrl = request.episodeUrl,
            userAgent = pages.userAgent,
            reason = "DM84 播放地址由脚本或加密链生成，静态解析没有拿到可播流",
            steps = steps.toList(),
        )
    }

    private suspend fun tryStaticHtml(request: StreamRequest, pages: PageSession): VideoStream? {
        val loaded = mutableListOf<Pair<String, String>>()
        loaded += request.episodeUrl to pages.html(request.episodeUrl)

        var depth = 1
        while (depth <= MAX_FRAME_DEPTH) {
            val (pageUrl, html) = loaded.last()
            val frameUrl = HtmlCandidates.iframeIn(html, pageUrl) ?: break
            val frameHtml = runCatching { pages.html(frameUrl, pageUrl) }.getOrNull()
                ?: break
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

    private suspend fun tryEncryptedConfig(
        decoded: String,
        episodeUrl: String,
        pages: PageSession,
    ): VideoStream? {
        if (!VideoStreamSniffer.isStaticAsset(decoded) && !VideoStreamSniffer.isAd(decoded)) {
            probeOrNull(pages, decoded, episodeUrl)?.let { return it }
        }
        val nextHtml = runCatching { pages.html(decoded, episodeUrl) }.getOrNull() ?: return null
        val candidates = HtmlCandidates.from(nextHtml, decoded).take(HtmlCandidates.MAX_CANDIDATES)
        for (candidate in candidates) {
            probeOrNull(pages, candidate, decoded)?.let { return it }
        }
        return null
    }

    /**
     * hhjx 播放器解析：播放页 iframe 指向 `*.hhplayer.com` 的播放器壳，
     * 页面内 `window.__HHJX_BOOTSTRAP__` 带一次性 `url / t / key`，
     * 用它 POST 同源 `/api/parse` 取回直链再探。
     * 返回的流地址按页面的 no-referrer 声明不带 Referer 探测。
     */
    private suspend fun tryHhjxParse(request: StreamRequest, pages: PageSession): VideoStream? {
        val pageHtml = requestOrNull { pages.html(request.episodeUrl) } ?: return null
        val frameUrl = HtmlCandidates.iframeIn(pageHtml, request.episodeUrl) ?: return null
        val frameHttp = frameUrl.toHttpUrlOrNull() ?: return null
        if (!isHhjxHost(frameHttp.host)) return null
        val frameHtml = requestOrNull { pages.html(frameUrl, request.episodeUrl) } ?: return null
        val bootstrap = parseHhjxBootstrap(frameHtml) ?: return null
        val apiUrl = frameHttp.newBuilder()
            .encodedPath(HHJX_PARSE_PATH)
            .query(null)
            .fragment(null)
            .build()
            .toString()
        val body = JSONObject()
            .put("url", bootstrap.url)
            .put("t", bootstrap.t)
            .put("key", bootstrap.key)
            .put("client_fallback", false)
            .toString()
        val response = requestOrNull { pages.postJson(apiUrl, body, frameUrl) } ?: return null
        val json = runCatching { JSONObject(response) }.getOrNull() ?: return null
        if (json.optInt("code") != 200) return null
        val streamUrl = json.optString("url").trim()
        if (streamUrl.isEmpty()) return null
        return probeOrNull(pages, streamUrl, referer = null)
    }

    /** 解析链里的可选请求：失败按没有结果继续下一步，协程取消照常抛出 */
    private suspend fun <T> requestOrNull(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun parseHhjxBootstrap(html: String): HhjxBootstrap? {
        val markerIndex = html.indexOf(HHJX_BOOTSTRAP_MARKER)
        if (markerIndex < 0) return null
        val assignIndex = html.indexOf('=', markerIndex + HHJX_BOOTSTRAP_MARKER.length)
        if (assignIndex < 0) return null
        val start = html.indexOf('{', assignIndex)
        if (start < 0) return null
        val end = matchingBraceEnd(html, start) ?: return null
        val json = runCatching { JSONObject(html.substring(start, end + 1)) }.getOrNull() ?: return null
        val url = json.optString("url").trim()
        val key = json.optString("key").trim()
        val t = json.optLong("t")
        if (url.isEmpty() || key.isEmpty() || t <= 0L) return null
        return HhjxBootstrap(url = url, key = key, t = t)
    }

    /** 从 JSON 对象起点找配平的右花括号（跳过字符串里的括号与转义） */
    private fun matchingBraceEnd(html: String, start: Int): Int? {
        var depth = 0
        var inString = false
        var escaped = false
        for (index in start until html.length) {
            val char = html[index]
            if (inString) {
                when {
                    escaped -> escaped = false
                    char == '\\' -> escaped = true
                    char == '"' -> inString = false
                }
                continue
            }
            when (char) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return index
                }
            }
        }
        return null
    }

    private fun isHhjxHost(host: String): Boolean =
        host == HHJX_ROOT_HOST || host.endsWith(".$HHJX_ROOT_HOST")

    private data class HhjxBootstrap(
        val url: String,
        val key: String,
        val t: Long,
    )

    private suspend fun probeOrNull(pages: PageSession, url: String, referer: String?): VideoStream? =
        try {
            pages.probe(url, referer)
        } catch (e: VideoSourceException) {
            null
        }

    private companion object {
        const val STEP_STATIC_HTML = "staticHtml"
        const val STEP_ENCRYPTED_CONFIG = "encryptedConfig"
        const val STEP_HHJX_API = "hhjxApi"
        const val MAX_FRAME_DEPTH = 2
        const val HHJX_BOOTSTRAP_MARKER = "__HHJX_BOOTSTRAP__"
        const val HHJX_PARSE_PATH = "/api/parse"
        const val HHJX_ROOT_HOST = "hhplayer.com"
    }
}
