package com.liomix.mikomi.core.data.source.video.plugin.stream.sites

import com.liomix.mikomi.core.data.source.video.StreamRequest
import com.liomix.mikomi.core.data.source.video.elapsedMillisSince
import com.liomix.mikomi.core.data.source.video.plugin.stream.PageSession
import com.liomix.mikomi.core.data.source.video.plugin.stream.StreamResolver
import com.liomix.mikomi.core.data.source.video.shared.PlaybackHeaders
import com.liomix.mikomi.core.model.video.PlanStep
import com.liomix.mikomi.core.model.video.PlanStepResult
import com.liomix.mikomi.core.model.video.VideoSourceException
import com.liomix.mikomi.core.model.video.VideoStream
import com.liomix.mikomi.core.model.video.VideoStreamPlan
import com.liomix.mikomi.core.network.video.plugin.PageClient
import com.liomix.mikomi.core.network.video.plugin.PageRequest
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject

/**
 * 小蜜蜂影院（xmfyy.vip / xmfyy.cc 同构镜像，规则 engine = "xmfyy"）：
 * 搜索与详情/选集走规则 XPath；播放页 `/vodplay/{vodId}-{line}-{index}.html` 不内嵌地址，
 * 页面脚本会异步请求 `GET /api/play-url?vodId=&playFrom={line}&index={index}`：
 * `playFrom` 是线路 code（covip / bfzym3u8 / jsm3u8…），`index` 是 1 起的集号；
 * 返回 `{code:200, mode:"native", url:"..."}`，url 是带签名的 mp4 或 m3u8，直接探流即可。
 */
@Singleton
class XmfyyStreamResolver @Inject constructor(
    private val pageClient: PageClient,
) : StreamResolver {

    override val engineId: String = "xmfyy"

    override suspend fun resolve(request: StreamRequest, pages: PageSession): VideoStreamPlan {
        val started = System.nanoTime()
        val stream = tryPlayApi(request, pages)
        val step = PlanStep(
            name = STEP_PLAY_API,
            result = if (stream != null) PlanStepResult.Matched else PlanStepResult.Missed,
            durationMs = elapsedMillisSince(started),
            host = stream?.let { PlaybackHeaders.hostOf(it.url) },
        )
        if (stream != null) return VideoStreamPlan.Native(stream, listOf(step))
        return VideoStreamPlan.Web(
            pageUrl = request.episodeUrl,
            userAgent = pages.userAgent,
            reason = "xmfyy 播放解析接口没有返回可播直链，交给网页嗅探",
            steps = listOf(step),
        )
    }

    private suspend fun tryPlayApi(request: StreamRequest, pages: PageSession): VideoStream? {
        val target = PlayTarget.parse(request.episodeUrl) ?: return null
        val apiUrl = "${target.origin}$PLAY_API_PATH?vodId=${target.vodId}" +
            "&playFrom=${URLEncoder.encode(target.playFrom, Charsets.UTF_8.name())}&index=${target.index}"
        val headers = PlaybackHeaders.page(
            PlaybackHeaders.resolveUserAgent(pages.rule.userAgent),
            request.episodeUrl,
        ) + ("Accept" to JSON_ACCEPT)
        val body = requestOrNull { pageClient.fetchPage(PageRequest(apiUrl, headers)) } ?: return null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        if (json.optInt("code") != SUCCESS_CODE) return null
        val streamUrl = json.optString("url").trim().takeIf { it.startsWith("http") } ?: return null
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

    /** 播放页地址里的三段：`/vodplay/{vodId}-{playFrom}-{index}.html` */
    private data class PlayTarget(
        val origin: String,
        val vodId: String,
        val playFrom: String,
        val index: String,
    ) {
        companion object {
            private val PATTERN = Regex("""/vodplay/(\d+)-([A-Za-z0-9]+)-(\d+)\.html""")

            fun parse(episodeUrl: String): PlayTarget? {
                val httpUrl = episodeUrl.toHttpUrlOrNull() ?: return null
                val match = PATTERN.find(httpUrl.encodedPath) ?: return null
                val origin = "${httpUrl.scheme}://${httpUrl.host}" +
                    if (httpUrl.port == 443 || httpUrl.port == 80) "" else ":${httpUrl.port}"
                return PlayTarget(
                    origin = origin,
                    vodId = match.groupValues[1],
                    playFrom = match.groupValues[2],
                    index = match.groupValues[3],
                )
            }
        }
    }

    private companion object {
        const val STEP_PLAY_API = "playApi"
        const val PLAY_API_PATH = "/api/play-url"
        const val SUCCESS_CODE = 200
        const val JSON_ACCEPT = "application/json"
    }
}
