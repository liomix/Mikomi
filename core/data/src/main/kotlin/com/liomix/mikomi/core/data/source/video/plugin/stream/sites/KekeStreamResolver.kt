package com.liomix.mikomi.core.data.source.video.plugin.stream.sites

import com.liomix.mikomi.core.data.source.video.StreamRequest
import com.liomix.mikomi.core.data.source.video.elapsedMillisSince
import com.liomix.mikomi.core.data.source.video.plugin.rule.VideoRuleDocument
import com.liomix.mikomi.core.data.source.video.plugin.stream.PageSession
import com.liomix.mikomi.core.data.source.video.plugin.stream.SearchDecorator
import com.liomix.mikomi.core.data.source.video.plugin.stream.StreamResolver
import com.liomix.mikomi.core.data.source.video.shared.PlaybackHeaders
import com.liomix.mikomi.core.model.video.PlanStep
import com.liomix.mikomi.core.model.video.PlanStepResult
import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.model.video.VideoSourceException
import com.liomix.mikomi.core.model.video.VideoStream
import com.liomix.mikomi.core.model.video.VideoStreamPlan
import com.liomix.mikomi.core.network.video.plugin.HttpStatusException
import com.liomix.mikomi.core.network.video.plugin.PageClient
import com.liomix.mikomi.core.network.video.plugin.PageRequest
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * keke（可可影视，镜像 keke1.app / kkys01~03.com 共用同一套页面，规则 engine = "keke"）：
 * 1. 搜索前先抓首页表单里的隐藏令牌 `t` 补到搜索地址（[SearchDecorator]），否则搜索页直接返回 0 条；
 * 2. 播放页内联 `const playSource = { src: "...", type: "..." }` 直接给出 m3u8 直链，探流即可；
 * 3. 拿不到（如 4K 线路换了播放器）→ Web 计划交给网页嗅探。
 */
@Singleton
class KekeStreamResolver @Inject constructor(
    private val pageClient: PageClient,
) : StreamResolver, SearchDecorator {

    override val engineId: String = "keke"

    @Volatile
    private var cachedToken: CachedToken? = null

    override suspend fun decorate(rule: VideoRuleDocument, searchUrl: String): String {
        val token = searchToken(rule, searchUrl) ?: return searchUrl
        val httpUrl = searchUrl.toHttpUrlOrNull() ?: return searchUrl
        return httpUrl.newBuilder().setQueryParameter(TOKEN_PARAM, token).build().toString()
    }

    /** 首页隐藏令牌短期缓存：同一令牌在多个镜像间通用，过期后重新抓首页 */
    private suspend fun searchToken(rule: VideoRuleDocument, searchUrl: String): String? {
        val now = System.currentTimeMillis()
        cachedToken?.let { if (now - it.fetchedAt < TOKEN_TTL_MS) return it.value }
        val homeUrl = homeUrlOf(searchUrl) ?: return null
        val headers = PlaybackHeaders.page(PlaybackHeaders.resolveUserAgent(rule.userAgent), null)
        val html = try {
            pageClient.fetchPage(PageRequest(homeUrl, headers))
        } catch (e: HttpStatusException) {
            throw VideoSourceException(VideoFailureReason.HttpError, "HTTP ${e.statusCode}", e)
        } catch (e: IOException) {
            throw VideoSourceException(VideoFailureReason.NetworkError, e.message ?: e::class.java.simpleName, e)
        } catch (e: IllegalArgumentException) {
            throw VideoSourceException(VideoFailureReason.RuleBroken, homeUrl, e)
        }
        val token = parseSearchToken(html) ?: return null
        cachedToken = CachedToken(value = token, fetchedAt = now)
        return token
    }

    override suspend fun resolve(request: StreamRequest, pages: PageSession): VideoStreamPlan {
        val started = System.nanoTime()
        val stream = tryPlaySource(request, pages)
        val step = PlanStep(
            name = STEP_PLAY_SOURCE,
            result = if (stream != null) PlanStepResult.Matched else PlanStepResult.Missed,
            durationMs = elapsedMillisSince(started),
            host = stream?.let { PlaybackHeaders.hostOf(it.url) },
        )
        if (stream != null) return VideoStreamPlan.Native(stream, listOf(step))
        return VideoStreamPlan.Web(
            pageUrl = request.episodeUrl,
            userAgent = pages.userAgent,
            reason = "keke 播放页没有解析到 playSource 直链（如 4K 线路），交给网页嗅探",
            steps = listOf(step),
        )
    }

    private suspend fun tryPlaySource(request: StreamRequest, pages: PageSession): VideoStream? {
        val html = requestOrNull { pages.html(request.episodeUrl) } ?: return null
        val streamUrl = parsePlaySource(html) ?: return null
        return probeOrNull(pages, streamUrl, request.episodeUrl) ?: probeOrNull(pages, streamUrl, null)
    }

    /** 播放页 `playSource` 对象里的 `src: "..."`；从标记往后截一段找，避免误抓页面其他 src */
    private fun parsePlaySource(html: String): String? {
        val marker = html.indexOf(PLAY_SOURCE_MARKER)
        if (marker < 0) return null
        val segment = html.substring(marker, minOf(html.length, marker + PLAY_SOURCE_WINDOW))
        return PLAY_SOURCE_SRC.find(segment)
            ?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    /** 首页搜索表单的隐藏令牌：`<input type="hidden" name="t" value="..."/>` */
    private fun parseSearchToken(html: String): String? {
        val input = TOKEN_INPUT.find(html)?.value ?: return null
        return TOKEN_VALUE.find(input)
            ?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun homeUrlOf(searchUrl: String): String? =
        searchUrl.toHttpUrlOrNull()?.newBuilder()
            ?.encodedPath("/")
            ?.query(null)
            ?.fragment(null)
            ?.build()
            ?.toString()

    /** 解析链里的可选请求：失败按没有结果继续下一步，协程取消照常抛出 */
    private suspend fun <T> requestOrNull(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private suspend fun probeOrNull(pages: PageSession, url: String, referer: String?): VideoStream? =
        try {
            pages.probe(url, referer)
        } catch (e: VideoSourceException) {
            null
        }

    private data class CachedToken(
        val value: String,
        val fetchedAt: Long,
    )

    private companion object {
        const val STEP_PLAY_SOURCE = "playSource"
        const val TOKEN_PARAM = "t"
        const val TOKEN_TTL_MS = 5 * 60 * 1000L
        const val PLAY_SOURCE_MARKER = "playSource"
        const val PLAY_SOURCE_WINDOW = 1200
        val TOKEN_INPUT = Regex("""<input[^>]*\bname=["']t["'][^>]*>""")
        val TOKEN_VALUE = Regex("""\bvalue=["']([^"']+)["']""")
        val PLAY_SOURCE_SRC = Regex("""src\s*:\s*"([^"]+)"""")
    }
}
