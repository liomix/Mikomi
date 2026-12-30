package com.liomix.mikomi.core.data.source.video.plugin.stream.sites

import com.liomix.mikomi.core.data.source.video.StreamRequest
import com.liomix.mikomi.core.data.source.video.elapsedMillisSince
import com.liomix.mikomi.core.data.source.video.plugin.rule.VideoRuleDocument
import com.liomix.mikomi.core.data.source.video.plugin.stream.PageSession
import com.liomix.mikomi.core.data.source.video.plugin.stream.SearchApi
import com.liomix.mikomi.core.data.source.video.plugin.stream.StreamResolver
import com.liomix.mikomi.core.data.source.video.shared.PlaybackHeaders
import com.liomix.mikomi.core.data.source.video.shared.support.PlayerConfig
import com.liomix.mikomi.core.model.video.PlanStep
import com.liomix.mikomi.core.model.video.PlanStepResult
import com.liomix.mikomi.core.model.video.VideoFailureReason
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
import org.json.JSONObject

/**
 * 次元方舟（cyfz.vip / cyfz.org 同构镜像，规则 engine = "cyfz"）：
 * 1. 搜索页被图片验证码拦下，但站点自带的 suggest 接口免验证：
 *    `GET /index.php/ajax/suggest?mid=1&wd=<关键词>&limit=10` 返回 `{id, name}`，拼成详情地址 `/pages/{id}.html`；
 * 2. 详情页与选集按规则里的 XPath 解析（`div.anthology-list-box` → `a[href*='/vodplay/']`）；
 * 3. 播放页 `player_aaaa` 的 `url` 是 encrypt=1 的百分号编码 m3u8（[PlayerConfig.decode] 解一次），
 *    解出来直接探流即可；失败交给网页嗅探。
 */
@Singleton
class CyfzStreamResolver @Inject constructor(
    private val pageClient: PageClient,
) : StreamResolver, SearchApi {

    override val engineId: String = "cyfz"

    override suspend fun search(rule: VideoRuleDocument, keyword: String): List<VideoSearchHit> {
        val encodedKeyword = URLEncoder.encode(keyword, Charsets.UTF_8.name())
        var lastFailure: Exception? = null
        for (base in rule.baseUrls.ifEmpty { listOf(rule.baseUrl) }) {
            val root = base.trimEnd('/')
            try {
                return searchAt(rule, root, encodedKeyword)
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
            cause?.message ?: rule.name,
            cause,
        )
    }

    private suspend fun searchAt(
        rule: VideoRuleDocument,
        root: String,
        encodedKeyword: String,
    ): List<VideoSearchHit> {
        val url = "$root$SUGGEST_PATH?mid=$SUGGEST_MID&wd=$encodedKeyword&limit=$SUGGEST_LIMIT"
        val headers = PlaybackHeaders.page(rule.userAgent, "$root/") + ("Accept" to JSON_ACCEPT)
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
        if (json.optInt("code") != SUGGEST_SUCCESS_CODE) {
            throw VideoSourceException(
                VideoFailureReason.HttpError,
                "code=${json.optInt("code")} ${json.optString("msg")}".trim(),
            )
        }
        val list = json.optJSONArray("list") ?: return emptyList()
        return (0 until list.length()).mapNotNull { index ->
            val item = list.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optInt("id").takeIf { it > 0 } ?: return@mapNotNull null
            val name = item.optString("name").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            VideoSearchHit(title = name, url = "$root/pages/$id.html")
        }
    }

    override suspend fun resolve(request: StreamRequest, pages: PageSession): VideoStreamPlan {
        val started = System.nanoTime()
        val stream = tryPlayer(request, pages)
        val step = PlanStep(
            name = STEP_PLAYER_CONFIG,
            result = if (stream != null) PlanStepResult.Matched else PlanStepResult.Missed,
            durationMs = elapsedMillisSince(started),
            host = stream?.let { PlaybackHeaders.hostOf(it.url) },
        )
        if (stream != null) return VideoStreamPlan.Native(stream, listOf(step))
        return VideoStreamPlan.Web(
            pageUrl = request.episodeUrl,
            userAgent = pages.userAgent,
            reason = "cyfz 播放页的 player_aaaa 没有解出可播直链，交给网页嗅探",
            steps = listOf(step),
        )
    }

    private suspend fun tryPlayer(request: StreamRequest, pages: PageSession): VideoStream? {
        val html = requestOrNull { pages.html(request.episodeUrl) } ?: return null
        val streamUrl = PlayerConfig.decode(html) ?: return null
        if (!streamUrl.startsWith("http")) return null
        return probeOrNull(pages, streamUrl, null) ?: probeOrNull(pages, streamUrl, request.episodeUrl)
    }

    /** 解析链里的可选请求：失败按没有结果继续下一步，协程取消照常抛出 */
    private suspend fun <T> requestOrNull(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private suspend fun probeOrNull(pages: PageSession, url: String, referer: String?): VideoStream? = try {
        pages.probe(url, referer)
    } catch (e: VideoSourceException) {
        null
    }

    private companion object {
        const val STEP_PLAYER_CONFIG = "playerConfig"
        const val SUGGEST_PATH = "/index.php/ajax/suggest"
        const val SUGGEST_MID = "1"
        const val SUGGEST_LIMIT = 10
        const val SUGGEST_SUCCESS_CODE = 1
        const val JSON_ACCEPT = "application/json"
    }
}
