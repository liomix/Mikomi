package com.liomix.mikomi.core.data.source.video.plugin.stream

import com.liomix.mikomi.core.data.source.video.plugin.rule.VideoRuleDocument
import com.liomix.mikomi.core.data.source.video.shared.PlaybackHeaders
import com.liomix.mikomi.core.data.source.video.shared.StreamValidator
import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.model.video.VideoSourceException
import com.liomix.mikomi.core.model.video.VideoStream
import com.liomix.mikomi.core.network.video.plugin.HttpStatusException
import com.liomix.mikomi.core.network.video.plugin.PageClient
import com.liomix.mikomi.core.network.video.plugin.PageRequest
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * 一次出流解析的页面会话：页面缓存 + 已打开页面计数 + 探流并发限流。
 *
 * 同一张播放页会被多个步骤反复用到（root 页、iframe 页、加密配置解出的下一跳），
 * 所以只在本次会话内缓存成功结果，不跨集复用；探流统一经 [PageClient] → [StreamValidator]，
 * 头由 [PlaybackHeaders] 按当前规则与当前 Referer 重新构造，不沿用缓存里的旧头。
 */
class PageSession internal constructor(
    private val pageClient: PageClient,
    val rule: VideoRuleDocument,
    private val gate: SearchGate? = null,
) {

    private val pageCache = mutableMapOf<String, String>()
    private val probeLimiter = Semaphore(PROBE_CONCURRENCY)

    /** 本次解析成功打开过几个页面，用于区分「页面打不开」与「页面里没有地址」 */
    var loadedPages: Int = 0
        private set

    /** 当前会话统一使用的 UA（规则 UA 或桌面 UA） */
    val userAgent: String
        get() = PlaybackHeaders.resolveUserAgent(rule.userAgent)

    /** 顶层页面抓取的默认 Referer：规则根地址 */
    val baseReferer: String?
        get() = rule.baseUrl.ifBlank { null }

    /**
     * 抓一个页面（命中本次会话缓存则不请求）；失败统一抛 VideoSourceException：
     * 非 2xx → HttpError，网络错误 → NetworkError，坏地址 → RuleBroken。
     */
    suspend fun html(url: String, referer: String? = baseReferer): String {
        pageCache[url]?.let { return it }
        val request = PageRequest(url, PlaybackHeaders.page(userAgent, referer))
        var html = fetchHtml(request, url)
        val activeGate = gate
        if (activeGate != null && activeGate.isChallenge(html) && unlockGate(activeGate, url)) {
            html = fetchHtml(request, url)
        }
        pageCache[url] = html
        loadedPages++
        return html
    }

    /** 抓页；403 时让站点验证门解锁一次再重试，其余错误照常翻译成 VideoSourceException */
    private suspend fun fetchHtml(request: PageRequest, url: String): String {
        try {
            return pageClient.fetchPage(request)
        } catch (e: HttpStatusException) {
            if (e.statusCode == HTTP_FORBIDDEN) {
                val activeGate = gate
                if (activeGate != null && unlockGate(activeGate, url)) {
                    return retryFetch(request, url)
                }
            }
            throw VideoSourceException(VideoFailureReason.HttpError, "HTTP ${e.statusCode}", e)
        } catch (e: IOException) {
            throw VideoSourceException(VideoFailureReason.NetworkError, e.message ?: e::class.java.simpleName, e)
        } catch (e: IllegalArgumentException) {
            throw VideoSourceException(VideoFailureReason.RuleBroken, url, e)
        }
    }

    private suspend fun retryFetch(request: PageRequest, url: String): String = try {
        pageClient.fetchPage(request)
    } catch (e: HttpStatusException) {
        throw VideoSourceException(VideoFailureReason.HttpError, "HTTP ${e.statusCode}", e)
    } catch (e: IOException) {
        throw VideoSourceException(VideoFailureReason.NetworkError, e.message ?: e::class.java.simpleName, e)
    } catch (e: IllegalArgumentException) {
        throw VideoSourceException(VideoFailureReason.RuleBroken, url, e)
    }

    private suspend fun unlockGate(gate: SearchGate, url: String): Boolean = try {
        gate.unlock(rule, url)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    /**
     * POST 一个 JSON 解析请求（如站点播放脚本的 `/api/parse`）：失败口径与 [html] 一致，
     * 非 2xx → HttpError，网络错误 → NetworkError。不进页面缓存（解析结果带时效）。
     */
    suspend fun postJson(url: String, json: String, referer: String? = baseReferer): String {
        val requestHeaders = PlaybackHeaders.page(userAgent, referer)
        return try {
            pageClient.postJson(url, json, requestHeaders)
        } catch (e: HttpStatusException) {
            throw VideoSourceException(VideoFailureReason.HttpError, "HTTP ${e.statusCode}", e)
        } catch (e: IOException) {
            throw VideoSourceException(VideoFailureReason.NetworkError, e.message ?: e::class.java.simpleName, e)
        } catch (e: IllegalArgumentException) {
            throw VideoSourceException(VideoFailureReason.RuleBroken, url, e)
        }
    }

    /** POST 一个表单请求（如站点播放接口）：失败口径与 [postJson] 一致 */
    suspend fun postForm(url: String, form: String, referer: String? = baseReferer): String {
        val requestHeaders = PlaybackHeaders.page(userAgent, referer)
        return try {
            pageClient.postForm(url, form, requestHeaders)
        } catch (e: HttpStatusException) {
            throw VideoSourceException(VideoFailureReason.HttpError, "HTTP ${e.statusCode}", e)
        } catch (e: IOException) {
            throw VideoSourceException(VideoFailureReason.NetworkError, e.message ?: e::class.java.simpleName, e)
        } catch (e: IllegalArgumentException) {
            throw VideoSourceException(VideoFailureReason.RuleBroken, url, e)
        }
    }

    /**
     * 探一次流地址：经 PageClient 取回原始回包，再由 StreamValidator 判类型 / 组装。
     * 失败抛 VideoSourceException（StreamUnreachable 等），由调用方决定换候选还是继续下一步。
     */
    suspend fun probe(url: String, referer: String?): VideoStream {
        val headers = PlaybackHeaders.playback(userAgent, referer)
        val result = probeLimiter.withPermit {
            try {
                pageClient.probeStream(url, headers)
            } catch (e: IOException) {
                throw VideoSourceException(
                    VideoFailureReason.StreamUnreachable,
                    e.message ?: e::class.java.simpleName,
                    e,
                )
            } catch (e: IllegalArgumentException) {
                throw VideoSourceException(VideoFailureReason.RuleBroken, url, e)
            }
        }
        return StreamValidator.toStream(url, result)
    }

    private companion object {
        const val PROBE_CONCURRENCY = 2
        const val HTTP_FORBIDDEN = 403
    }
}
