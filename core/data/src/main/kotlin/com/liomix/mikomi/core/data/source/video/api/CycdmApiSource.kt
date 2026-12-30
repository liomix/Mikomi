package com.liomix.mikomi.core.data.source.video.api

import com.liomix.mikomi.core.data.source.video.StreamRequest
import com.liomix.mikomi.core.data.source.video.elapsedMillisSince
import com.liomix.mikomi.core.data.source.video.shared.PlaybackHeaders
import com.liomix.mikomi.core.data.source.video.shared.StreamValidator
import com.liomix.mikomi.core.model.video.PlanStep
import com.liomix.mikomi.core.model.video.PlanStepResult
import com.liomix.mikomi.core.model.video.VideoEpisode
import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.model.video.VideoLine
import com.liomix.mikomi.core.model.video.VideoSearchHit
import com.liomix.mikomi.core.model.video.VideoSourceException
import com.liomix.mikomi.core.model.video.VideoStream
import com.liomix.mikomi.core.model.video.VideoStreamPlan
import com.liomix.mikomi.core.network.video.plugin.HttpStatusException
import com.liomix.mikomi.core.network.video.plugin.PageClient
import com.liomix.mikomi.core.network.video.plugin.PageRequest
import java.io.IOException
import java.net.URLEncoder
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/**
 * 次元城（cycani.org）API 源：站点是 SPA，搜索 / 选集 / 出流全部走 `{base}/api` 的 JSON 接口。
 *
 * 1. 搜索 `GET /videos/search?q=&page=1&page_size=20` → 详情地址 `{base}/anime/{videoId}`；
 * 2. 选集 `GET /videos/{id}` 取 `play_from` 线路，再按线路翻页 `GET /videos/{id}/sections`；
 * 3. 出流 `GET /v2/sections/{sectionId}/play-url` 必须带登录 token（`POST /auth/login` 拿，
 *    返回的 token 已自带 `Bearer ` 前缀）；token 缓存到过期或 401 时重登一次，拿直链探流。
 */
@Singleton
class CycdmApiSource @Inject constructor(
    private val pageClient: PageClient,
) : ApiSource {

    override val sourceId: String = SOURCE_ID
    override val name: String = NAME
    override val baseUrl: String = BASE_URL

    private val tokenMutex = Mutex()

    @Volatile
    private var cachedToken: CachedToken? = null

    override suspend fun search(keyword: String): List<VideoSearchHit> {
        val url = "${apiBase()}/videos/search?q=${URLEncoder.encode(keyword, Charsets.UTF_8.name())}" +
            "&page=1&page_size=$SEARCH_PAGE_SIZE"
        val data = fetchData(url)
        val list = data.optJSONArray("list") ?: return emptyList()
        return (0 until list.length()).mapNotNull { index ->
            val item = list.optJSONObject(index) ?: return@mapNotNull null
            val videoId = item.optInt("video_id").takeIf { it > 0 } ?: return@mapNotNull null
            val title = item.optString("title").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            VideoSearchHit(title = title, url = "$BASE_URL/anime/$videoId")
        }
    }

    override suspend fun episodes(detailUrl: String): List<VideoLine> {
        val videoId = videoIdOf(detailUrl)
            ?: throw VideoSourceException(VideoFailureReason.RuleBroken, detailUrl)
        val detail = fetchData("${apiBase()}/videos/$videoId")
        val playFrom = detail.optJSONArray("play_from") ?: return emptyList()
        val lines = mutableListOf<VideoLine>()
        for (index in 0 until playFrom.length()) {
            val source = playFrom.optJSONObject(index) ?: continue
            val code = source.optString("code").trim()
            if (code.isEmpty()) continue
            val episodes = sectionsOf(videoId, code)
            if (episodes.isEmpty()) continue
            lines += VideoLine(name = "线路${lines.size + 1}", episodes = episodes)
        }
        return lines
    }

    override suspend fun resolve(request: StreamRequest): VideoStreamPlan {
        val started = System.nanoTime()
        val stream = tryPlayUrl(request)
        val step = PlanStep(
            name = STEP_PLAY_URL,
            result = if (stream != null) PlanStepResult.Matched else PlanStepResult.Missed,
            durationMs = elapsedMillisSince(started),
            host = stream?.let { PlaybackHeaders.hostOf(it.url) },
        )
        if (stream != null) return VideoStreamPlan.Native(stream, listOf(step))
        return VideoStreamPlan.Web(
            pageUrl = request.episodeUrl,
            userAgent = PlaybackHeaders.resolveUserAgent(""),
            reason = "cycdm 播放地址接口没有返回可播流（登录态失效或接口异常），交给网页播放",
            steps = listOf(step),
        )
    }

    /** 按线路翻页取完所有选集；单页 100 条，取到总数或空页即停 */
    private suspend fun sectionsOf(videoId: String, playerCode: String): List<VideoEpisode> {
        val episodes = mutableListOf<VideoEpisode>()
        val encodedCode = URLEncoder.encode(playerCode, Charsets.UTF_8.name())
        var page = 1
        while (page <= MAX_SECTION_PAGES) {
            val url = "${apiBase()}/videos/$videoId/sections?player_code=$encodedCode" +
                "&page=$page&page_size=$SECTION_PAGE_SIZE"
            val data = fetchData(url)
            val list = data.optJSONArray("list") ?: break
            if (list.length() == 0) break
            for (index in 0 until list.length()) {
                val section = list.optJSONObject(index) ?: continue
                val sectionId = section.optInt("id").takeIf { it > 0 } ?: continue
                val title = section.optString("title").trim().ifEmpty { "第 ${episodes.size + 1} 集" }
                episodes += VideoEpisode(
                    title = title,
                    url = "$BASE_URL/anime/$videoId/play/$sectionId",
                )
            }
            val total = data.optJSONObject("pager")?.optInt("total") ?: 0
            if (total <= 0 || episodes.size >= total) break
            page++
        }
        return episodes
    }

    private suspend fun tryPlayUrl(request: StreamRequest): VideoStream? {
        val sectionId = sectionIdOf(request.episodeUrl) ?: return null
        val response = authedGet("${apiBase()}/v2/sections/$sectionId/play-url") ?: return null
        val json = runCatching { JSONObject(response) }.getOrNull() ?: return null
        if (json.optInt("code") != 0) return null
        val streamUrl = json.optJSONObject("data")?.optString("url")?.trim().orEmpty()
        if (streamUrl.isEmpty()) return null
        return probeOrNull(streamUrl, null) ?: probeOrNull(streamUrl, request.episodeUrl)
    }

    /** 带登录态的 GET：401 说明缓存 token 失效，重登一次再试 */
    private suspend fun authedGet(url: String): String? {
        val token = tokenFor(forceRefresh = false) ?: return null
        return try {
            pageClient.fetchPage(PageRequest(url, apiHeaders(token)))
        } catch (e: HttpStatusException) {
            if (e.statusCode != HTTP_UNAUTHORIZED) return null
            val fresh = tokenFor(forceRefresh = true) ?: return null
            requestOrNull { pageClient.fetchPage(PageRequest(url, apiHeaders(fresh))) }
        } catch (e: IOException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    /** 登录 token 缓存：同一进程内复用，过期或 401 时重新登录 */
    private suspend fun tokenFor(forceRefresh: Boolean): String? = tokenMutex.withLock {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            cachedToken?.takeIf { now - it.fetchedAtMs < TOKEN_TTL_MS }?.let { return@withLock it.value }
        }
        val body = JSONObject()
            .put("username", ACCOUNT_USERNAME)
            .put("password", ACCOUNT_PASSWORD)
            .toString()
        val response = requestOrNull { pageClient.postJson("${apiBase()}/auth/login", body, apiHeaders()) }
            ?: return@withLock null
        val json = runCatching { JSONObject(response) }.getOrNull() ?: return@withLock null
        if (json.optInt("code") != 0) return@withLock null
        val token = json.optJSONObject("data")?.optString("token")?.trim()
            ?.takeIf { it.isNotEmpty() } ?: return@withLock null
        cachedToken = CachedToken(value = bearer(token), fetchedAtMs = now)
        cachedToken?.value
    }

    /** 接口请求头：浏览器式 UA + 站点要求的 App 头；登录后追加 Authorization */
    private fun apiHeaders(token: String? = null): Map<String, String> = buildMap {
        putAll(PlaybackHeaders.page(userAgent = "", referer = "$BASE_URL/"))
        put("Accept", "application/json")
        put("X-App-Name", APP_NAME)
        put("X-App-Version", APP_VERSION)
        put("X-Time-Zone", TimeZone.getDefault().id)
        put("Origin", BASE_URL)
        if (token != null) put("Authorization", bearer(token))
    }

    /** 读一个 `code=0` 的接口响应并返回 data 对象；HTTP / 网络 / 业务错误统一抛 VideoSourceException */
    private suspend fun fetchData(url: String): JSONObject {
        val body = try {
            pageClient.fetchPage(PageRequest(url, apiHeaders()))
        } catch (e: HttpStatusException) {
            throw VideoSourceException(VideoFailureReason.HttpError, "HTTP ${e.statusCode}", e)
        } catch (e: IOException) {
            throw VideoSourceException(VideoFailureReason.NetworkError, e.message ?: e::class.java.simpleName, e)
        } catch (e: IllegalArgumentException) {
            throw VideoSourceException(VideoFailureReason.RuleBroken, url, e)
        }
        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: throw VideoSourceException(VideoFailureReason.RuleBroken, "JSON")
        val code = json.optInt("code", -1)
        if (code != 0) {
            throw VideoSourceException(VideoFailureReason.HttpError, "code=$code ${json.optString("msg")}".trim())
        }
        return json.optJSONObject("data") ?: JSONObject()
    }

    private suspend fun probeOrNull(url: String, referer: String?): VideoStream? = try {
        val headers = PlaybackHeaders.playback(userAgent = "", referer = referer)
        StreamValidator.toStream(url, pageClient.probeStream(url, headers))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun videoIdOf(detailUrl: String): String? =
        ANIME_ID.find(detailUrl)?.groupValues?.getOrNull(1)
            ?: detailUrl.trim().toIntOrNull()?.toString()

    private fun sectionIdOf(episodeUrl: String): String? =
        SECTION_ID.find(episodeUrl)?.groupValues?.getOrNull(1)

    private fun apiBase(): String = "${BASE_URL.trimEnd('/')}/api"

    private fun bearer(token: String): String =
        if (token.startsWith("Bearer ", ignoreCase = true)) token else "Bearer $token"

    /** 解析链里的可选请求：失败按没有结果继续下一步，协程取消照常抛出 */
    private suspend fun <T> requestOrNull(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private data class CachedToken(val value: String, val fetchedAtMs: Long)

    private companion object {
        const val SOURCE_ID = "CYCDM"
        const val NAME = "CYCDM"
        const val BASE_URL = "https://www.cycani.org"
        const val APP_NAME = "cyc_web"
        const val APP_VERSION = "cycweb"
        const val ACCOUNT_USERNAME = "liobot1111"
        const val ACCOUNT_PASSWORD = "liobot1111@qq.com"
        const val STEP_PLAY_URL = "playUrl"
        const val SEARCH_PAGE_SIZE = 20
        const val SECTION_PAGE_SIZE = 100
        const val MAX_SECTION_PAGES = 50
        const val HTTP_UNAUTHORIZED = 401
        const val TOKEN_TTL_MS = 12 * 60 * 60 * 1000L
        val ANIME_ID = Regex("""/anime/(\d+)""")
        val SECTION_ID = Regex("""/play/(\d+)""")
    }
}
