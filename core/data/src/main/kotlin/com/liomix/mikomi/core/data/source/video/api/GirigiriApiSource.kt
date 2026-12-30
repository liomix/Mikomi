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
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject

/**
 * GiriGiri（ani.girigirilove.com）API 源：站点是 SPA，搜索 / 详情 / 出流全部走
 * `https://m3u8.girigirilove.com/api.php` 的 JSON 接口，免登录。
 *
 * 1. 搜索 `GET /Vod/get_list?vod_name=&offset=0&limit=20` → `info.rows[]` 的 `vod_id / vod_name`；
 * 2. 选集 `GET /Vod/get_detail?vod_id=&user_id=` → `vod_play_url`（`$$$` 分线路、`#` 分集、`$` 分集名与地址）；
 * 3. 出流：每集地址本身就是 m3u8 直链，重新按 `vodId / sourceIndex / episodeIndex` 取一次再探流。
 */
@Singleton
class GirigiriApiSource @Inject constructor(
    private val pageClient: PageClient,
) : ApiSource {

    override val sourceId: String = SOURCE_ID
    override val name: String = NAME
    override val baseUrl: String = SITE_BASE

    override suspend fun search(keyword: String): List<VideoSearchHit> {
        val url = "$API_BASE/Vod/get_list?vod_name=${URLEncoder.encode(keyword, Charsets.UTF_8.name())}" +
            "&offset=0&limit=$SEARCH_LIMIT"
        val info = fetchInfo(url)
        val rows = info.optJSONArray("rows") ?: return emptyList()
        return (0 until rows.length()).mapNotNull { index ->
            val item = rows.optJSONObject(index) ?: return@mapNotNull null
            val vodId = item.optInt("vod_id").takeIf { it > 0 } ?: return@mapNotNull null
            val title = item.optString("vod_name").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            VideoSearchHit(title = title, url = "$SITE_BASE/play/$vodId")
        }
    }

    override suspend fun episodes(detailUrl: String): List<VideoLine> {
        val vodId = vodIdOf(detailUrl) ?: throw VideoSourceException(VideoFailureReason.RuleBroken, detailUrl)
        val info = fetchInfo("$API_BASE/Vod/get_detail?vod_id=$vodId&user_id=")
        val lines = parseLines(info.optString("vod_play_url"), vodId)
        return lines
    }

    override suspend fun resolve(request: StreamRequest): VideoStreamPlan {
        val started = System.nanoTime()
        val stream = tryStream(request)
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
            reason = "girigiri 详情接口没有返回可播直链，交给网页播放",
            steps = listOf(step),
        )
    }

    /** 把 `vod_play_url`（`$$$` 分线路、`#` 分集、`$` 分集名与地址）拆成线路与剧集 */
    private fun parseLines(raw: String, vodId: Int): List<VideoLine> {
        if (raw.isBlank()) return emptyList()
        val lines = mutableListOf<VideoLine>()
        raw.split(LINE_SEPARATOR).forEachIndexed { lineIndex, line ->
            if (line.isBlank()) return@forEachIndexed
            val episodes = line.split(EPISODE_SEPARATOR).mapIndexedNotNull { episodeIndex, entry ->
                val trimmed = entry.trim()
                if (trimmed.isEmpty()) return@mapIndexedNotNull null
                val separator = trimmed.indexOf('$')
                val title = if (separator >= 0) trimmed.substring(0, separator).trim() else ""
                val streamUrl = if (separator >= 0) trimmed.substring(separator + 1).trim() else trimmed
                if (streamUrl.isEmpty()) return@mapIndexedNotNull null
                VideoEpisode(
                    title = title.ifBlank { "第 ${episodeIndex + 1} 集" },
                    url = "$SITE_BASE/play/$vodId?sourceIndex=$lineIndex&episodeIndex=$episodeIndex",
                )
            }
            if (episodes.isNotEmpty()) {
                lines += VideoLine(name = "线路${lines.size + 1}", episodes = episodes)
            }
        }
        return lines
    }

    private suspend fun tryStream(request: StreamRequest): VideoStream? {
        val streamUrl = resolveStreamUrl(request) ?: return null
        return probeOrNull(streamUrl)
    }

    /** 按逻辑播放地址里的 `vodId / sourceIndex / episodeIndex` 重新向详情接口取这一集的直链 */
    private suspend fun resolveStreamUrl(request: StreamRequest): String? {
        val httpUrl = request.episodeUrl.toHttpUrlOrNull() ?: return null
        val vodId = vodIdOf(httpUrl.encodedPath) ?: return null
        val sourceIndex = httpUrl.queryParameter(SOURCE_INDEX_PARAM)?.toIntOrNull() ?: 0
        val episodeIndex = httpUrl.queryParameter(EPISODE_INDEX_PARAM)?.toIntOrNull() ?: 0
        val info = requestOrNull { fetchInfo("$API_BASE/Vod/get_detail?vod_id=$vodId&user_id=") } ?: return null
        val lines = info.optString("vod_play_url").split(LINE_SEPARATOR)
        val line = lines.getOrNull(sourceIndex) ?: return null
        val entry = line.split(EPISODE_SEPARATOR).getOrNull(episodeIndex)?.trim() ?: return null
        val separator = entry.indexOf('$')
        val url = if (separator >= 0) entry.substring(separator + 1).trim() else entry
        return url.takeIf { it.startsWith("http") }
    }

    /** 读一个 `code=1` 的接口响应并返回 info 对象；HTTP / 网络 / 业务错误统一抛 VideoSourceException */
    private suspend fun fetchInfo(url: String): JSONObject {
        val headers = PlaybackHeaders.page(userAgent = "", referer = "$SITE_BASE/") +
            ("Accept" to JSON_ACCEPT)
        val body = try {
            pageClient.fetchPage(PageRequest(url, headers))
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
        if (code != SUCCESS_CODE) {
            throw VideoSourceException(VideoFailureReason.HttpError, "code=$code ${json.optString("msg")}".trim())
        }
        return json.optJSONObject("info") ?: JSONObject()
    }

    private suspend fun probeOrNull(url: String): VideoStream? = try {
        val headers = PlaybackHeaders.playback(userAgent = "", referer = null)
        StreamValidator.toStream(url, pageClient.probeStream(url, headers))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun vodIdOf(value: String): Int? =
        VOD_ID.find(value)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: value.trim().toIntOrNull()?.takeIf { it > 0 }

    /** 解析链里的可选请求：失败按没有结果继续下一步，协程取消照常抛出 */
    private suspend fun <T> requestOrNull(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private companion object {
        const val SOURCE_ID = "GIRIGIRI"
        const val NAME = "GIRIGIRI"
        const val SITE_BASE = "https://ani.girigirilove.com"
        const val API_BASE = "https://m3u8.girigirilove.com/api.php"
        const val SEARCH_LIMIT = 20
        const val SUCCESS_CODE = 1
        const val JSON_ACCEPT = "application/json"
        const val LINE_SEPARATOR = "\$\$\$"
        const val EPISODE_SEPARATOR = "#"
        const val SOURCE_INDEX_PARAM = "sourceIndex"
        const val EPISODE_INDEX_PARAM = "episodeIndex"
        const val STEP_PLAY_URL = "playUrl"
        val VOD_ID = Regex("""/play/(\d+)""")
    }
}
