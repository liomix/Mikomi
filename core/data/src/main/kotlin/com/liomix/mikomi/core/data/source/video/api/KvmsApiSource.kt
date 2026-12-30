package com.liomix.mikomi.core.data.source.video.api

import android.util.Base64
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
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import org.jsoup.Jsoup

/**
 * 4k影视（4kvms.org / 4kvms.com / 4kvm.top / 4kvm.org 四个同构镜像）API 源。
 *
 * 站点是服务端渲染的 Tailwind 页面，搜索与播放页直接抓 HTML（jsoup 解析），出流走站内接口：
 * 1. 搜索 `GET {base}/search?q=` → 卡片 `a[data-vod]`，标题 `h3`，详情即第一集的 `/play/{slug}`；
 * 2. 选集：播放页 `a[data-line]`（`data-line` 分线路、`data-episode` 分集、`dataid` 是集 id）；
 * 3. 出流：播放页的 `userlink` 与当前集 `dataid` 用来构造 `GET {base}/video/play` 参数
 *    （页面 WASM `build_play_url` 的等价算法，见 [playUrl]）：
 *    - `t` = 当前毫秒；
 *    - `s` = HMAC-SHA256(key = slug, msg = "$dataid:$t:$slug") 的前 16 字节 hex；
 *    - `k` = base64url(play_key 的 UTF-8 字节 XOR 循环密钥 `nbmovie2024secretkey`)；
 *    - `session_id` = 随机 32 hex，`switches = 0`；
 *    响应 `data.quality_urls[].url` 是带签名的 m3u8，探流即可。
 */
@Singleton
class KvmsApiSource @Inject constructor(
    private val pageClient: PageClient,
) : ApiSource {

    override val sourceId: String = SOURCE_ID
    override val name: String = NAME
    override val baseUrl: String = SITE_BASES.first()

    override suspend fun search(keyword: String): List<VideoSearchHit> {
        val path = "/search?q=${URLEncoder.encode(keyword, Charsets.UTF_8.name())}"
        var lastFailure: Exception? = null
        for (base in SITE_BASES) {
            try {
                val html = fetchHtml(base + path, "$base/")
                return parseSearch(html, base)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastFailure = e
            }
        }
        val cause = lastFailure
        if (cause is VideoSourceException) throw cause
        throw VideoSourceException(
            VideoFailureReason.NetworkError,
            cause?.message ?: NAME,
            cause,
        )
    }

    override suspend fun episodes(detailUrl: String): List<VideoLine> {
        val html = fetchHtml(detailUrl, originOf(detailUrl)?.plus("/"))
        return parseEpisodes(html, detailUrl)
    }

    override suspend fun resolve(request: StreamRequest): VideoStreamPlan {
        val started = System.nanoTime()
        val stream = tryPlay(request)
        val step = PlanStep(
            name = STEP_PLAY_API,
            result = if (stream != null) PlanStepResult.Matched else PlanStepResult.Missed,
            durationMs = elapsedMillisSince(started),
            host = stream?.let { PlaybackHeaders.hostOf(it.url) },
        )
        if (stream != null) return VideoStreamPlan.Native(stream, listOf(step))
        return VideoStreamPlan.Web(
            pageUrl = request.episodeUrl,
            userAgent = PlaybackHeaders.resolveUserAgent(""),
            reason = "4kvms 播放接口没有返回可播直链（令牌或签名校验未通过），交给网页播放",
            steps = listOf(step),
        )
    }

    private fun parseSearch(html: String, base: String): List<VideoSearchHit> {
        val document = Jsoup.parse(html, base)
        return document.select("a[data-vod]").mapNotNull { anchor ->
            val href = anchor.absUrl("href").ifBlank { anchor.attr("href") }
            if (!href.contains("/play/")) return@mapNotNull null
            val title = anchor.selectFirst("h3")?.text()?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: anchor.selectFirst("img")?.attr("alt")?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@mapNotNull null
            VideoSearchHit(title = title, url = href)
        }
    }

    private fun parseEpisodes(html: String, detailUrl: String): List<VideoLine> {
        val document = Jsoup.parse(html, detailUrl)
        val anchors = document.select("a[data-line]")
            .ifEmpty { document.select("a.episode-link") }
        if (anchors.isEmpty()) return emptyList()

        // data-line 分线路（按出现顺序编号）；同一线路按 data-episode 升序
        val grouped = LinkedHashMap<String, MutableList<Pair<Int, VideoEpisode>>>()
        anchors.forEachIndexed { index, anchor ->
            val href = anchor.absUrl("href").ifBlank { anchor.attr("href") }
            if (!href.contains("/play/")) return@forEachIndexed
            val lineKey = anchor.attr("data-line").ifBlank { "1" }
            val episodeOrder = anchor.attr("data-episode").toIntOrNull() ?: (index + 1)
            val title = anchor.text().trim().ifBlank { "第 ${episodeOrder} 集" }
            grouped.getOrPut(lineKey) { mutableListOf() }
                .add(episodeOrder to VideoEpisode(title = title, url = href))
        }
        return grouped.values
            .map { entries -> entries.sortedBy { it.first }.map { it.second }.distinctBy { it.url } }
            .filter { it.isNotEmpty() }
            .mapIndexed { index, episodes -> VideoLine(name = "线路${index + 1}", episodes = episodes) }
    }

    private suspend fun tryPlay(request: StreamRequest): VideoStream? {
        val episodeUrl = request.episodeUrl
        val origin = originOf(episodeUrl) ?: return null
        val slug = episodeUrl.toHttpUrlOrNull()?.pathSegments?.lastOrNull { it.isNotBlank() } ?: return null
        val html = requestOrNull { fetchHtml(episodeUrl, "$origin/") } ?: return null
        val document = Jsoup.parse(html, episodeUrl)
        val currentHref = "/play/$slug"
        val dataId = document.select("a[data-line]")
            .firstOrNull { anchor ->
                val href = anchor.absUrl("href").ifBlank { anchor.attr("href") }
                href == episodeUrl || href.endsWith(currentHref)
            }
            ?.attr("dataid")
            ?.takeIf { it.isNotBlank() }
            ?: return null
        val userlink = USERLINK.find(html)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
            ?: return null

        val t = System.currentTimeMillis()
        val s = hmacSha256Hex(slug, "$dataId:$t:$slug").take(32)
        val k = encodePlayKey(userlink)
        val sessionId = UUID.randomUUID().toString().replace("-", "")
        val apiUrl = "$origin/video/play?p=$dataId" +
            "&v=${URLEncoder.encode(slug, Charsets.UTF_8.name())}" +
            "&q=$DEFAULT_QUALITY" +
            "&s=$s&t=$t" +
            "&k=${URLEncoder.encode(k, Charsets.UTF_8.name())}" +
            "&session_id=$sessionId&switches=0"
        val headers = PlaybackHeaders.page(PlaybackHeaders.resolveUserAgent(""), episodeUrl) +
            ("Accept" to JSON_ACCEPT)
        val body = requestOrNull { pageClient.fetchPage(PageRequest(apiUrl, headers)) } ?: return null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        if (json.optInt("code") != SUCCESS_CODE) return null
        val qualities = json.optJSONObject("data")?.optJSONArray("quality_urls") ?: return null
        for (index in 0 until qualities.length()) {
            val url = qualities.optJSONObject(index)?.optString("url")?.trim().orEmpty()
            if (url.isEmpty()) continue
            val stream = probeOrNull(url, null) ?: probeOrNull(url, episodeUrl)
            if (stream != null) return stream
        }
        return null
    }

    private suspend fun fetchHtml(url: String, referer: String?): String {
        val headers = PlaybackHeaders.page(PlaybackHeaders.resolveUserAgent(""), referer)
        return try {
            pageClient.fetchPage(PageRequest(url, headers))
        } catch (e: HttpStatusException) {
            throw VideoSourceException(VideoFailureReason.HttpError, "HTTP ${e.statusCode}", e)
        } catch (e: IOException) {
            throw VideoSourceException(VideoFailureReason.NetworkError, e.message ?: e::class.java.simpleName, e)
        } catch (e: IllegalArgumentException) {
            throw VideoSourceException(VideoFailureReason.RuleBroken, url, e)
        }
    }

    private fun originOf(url: String): String? {
        val httpUrl = url.toHttpUrlOrNull() ?: return null
        val port = if (httpUrl.port == 443 && httpUrl.scheme == "https" || httpUrl.port == 80 && httpUrl.scheme == "http") {
            ""
        } else {
            ":${httpUrl.port}"
        }
        return "${httpUrl.scheme}://${httpUrl.host}$port"
    }

    /** `s`：HMAC-SHA256(key = slug, msg = "$dataId:$t:$slug") 的 hex（取前 16 字节） */
    private fun hmacSha256Hex(key: String, message: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(message.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    /** `k`：play_key 的 UTF-8 字节与固定密钥循环 XOR 后做 URL-safe base64（带 padding） */
    private fun encodePlayKey(playKey: String): String {
        if (playKey.isEmpty() || playKey == "0") return "0"
        val key = PLAY_KEY_SECRET.toByteArray(Charsets.UTF_8)
        val raw = playKey.toByteArray(Charsets.UTF_8)
        val out = ByteArray(raw.size) { index ->
            (raw[index].toInt() xor key[index % key.size].toInt()).toByte()
        }
        return Base64.encodeToString(out, Base64.URL_SAFE or Base64.NO_WRAP)
    }

    private suspend fun probeOrNull(url: String, referer: String?): VideoStream? = try {
        val headers = PlaybackHeaders.playback(userAgent = "", referer = referer)
        StreamValidator.toStream(url, pageClient.probeStream(url, headers))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** 解析链里的可选请求：失败按没有结果继续下一步，协程取消照常抛出 */
    private suspend fun <T> requestOrNull(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private companion object {
        const val SOURCE_ID = "4KVMS"
        const val NAME = "4KVMS"
        val SITE_BASES = listOf(
            "https://www.4kvms.org",
            "https://www.4kvms.com",
            "https://www.4kvm.top",
            "https://www.4kvm.org",
        )
        const val DEFAULT_QUALITY = "1080"
        const val SUCCESS_CODE = 200
        const val JSON_ACCEPT = "application/json"
        const val STEP_PLAY_API = "playApi"
        const val PLAY_KEY_SECRET = "nbmovie2024secretkey"
        val USERLINK = Regex("""userlink\s*:\s*['"]([^'"]*)['"]""")
    }
}
