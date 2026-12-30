package com.liomix.mikomi.core.data.source.video.plugin.stream.sites

import com.liomix.mikomi.core.data.source.video.StreamRequest
import com.liomix.mikomi.core.data.source.video.elapsedMillisSince
import com.liomix.mikomi.core.data.source.video.plugin.stream.PageSession
import com.liomix.mikomi.core.data.source.video.plugin.stream.StreamResolver
import com.liomix.mikomi.core.data.source.video.shared.PlaybackHeaders
import com.liomix.mikomi.core.data.source.video.shared.support.PlayerConfig
import com.liomix.mikomi.core.model.video.PlanStep
import com.liomix.mikomi.core.model.video.PlanStepResult
import com.liomix.mikomi.core.model.video.VideoSourceException
import com.liomix.mikomi.core.model.video.VideoStream
import com.liomix.mikomi.core.model.video.VideoStreamPlan
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject

/**
 * LIBVIO 的出流链（规则 engine = "libvio"，四个同构镜像共享同一套页面）：
 * 1. 播放页 `player_aaaa`：`from = yd189`，`url` 是服务器自定的 encrypt=3 密文（原样透传，不本地解）；
 * 2. 先请求一次 `auth/api/user.php?action=me` 拿到 `lv_did / lv_csrf` 会话 Cookie（页面脚本本来也会调）；
 * 3. 播放器壳页 `/vid/yd.php?url=<密文>&next=..&id=..&nid=..` 内联 `window.LIBVIO_CFG`，带解析地址 `parseUrl` 与 `rawUrl`；
 * 4. POST `parseUrl`（JSON `{url, ep}`）拿回带签名的 mp4 直链，探流即可；
 * 5. 其它线路 / 任一环失败 → Web 计划交给网页嗅探。
 *
 * 站点的 CDN JS-PoW 验证由 PageClient 在抓页时透明处理。
 */
@Singleton
class LibvioStreamResolver @Inject constructor() : StreamResolver {

    override val engineId: String = "libvio"

    override suspend fun resolve(request: StreamRequest, pages: PageSession): VideoStreamPlan {
        val started = System.nanoTime()
        val stream = tryParse(request, pages)
        val step = PlanStep(
            name = STEP_PARSE_API,
            result = if (stream != null) PlanStepResult.Matched else PlanStepResult.Missed,
            durationMs = elapsedMillisSince(started),
            host = stream?.let { PlaybackHeaders.hostOf(it.url) },
        )
        if (stream != null) return VideoStreamPlan.Native(stream, listOf(step))
        return VideoStreamPlan.Web(
            pageUrl = request.episodeUrl,
            userAgent = pages.userAgent,
            reason = "libvio 播放页没有解析到直达流地址（非 yd189 线路或解析接口未返回直链），交给网页嗅探",
            steps = listOf(step),
        )
    }

    private suspend fun tryParse(request: StreamRequest, pages: PageSession): VideoStream? {
        val playHtml = requestOrNull { pages.html(request.episodeUrl) } ?: return null
        val player = PlayerConfig.config(playHtml) ?: return null
        if (!PLAYER_YD.equals(player.optString("from").trim(), ignoreCase = true)) return null
        val encUrl = player.optString("url").trim()
        if (encUrl.isEmpty()) return null

        val origin = originOf(request.episodeUrl) ?: return null
        val shellUrl = ydShellUrl(origin, player, encUrl) ?: return null

        // 壳页会校验 auth 会话下发的 lv_did / lv_csrf Cookie；页面脚本本身也会先请求这个接口
        requestOrNull { pages.html("$origin$AUTH_USER_PATH", request.episodeUrl) }
        val shellHtml = requestOrNull { pages.html(shellUrl, request.episodeUrl) } ?: return null
        val config = parseLibvioConfig(shellHtml) ?: return null
        val parseUrl = config.optString("parseUrl").trim()
        val rawUrl = config.optString("rawUrl").trim()
        if (parseUrl.isEmpty() || rawUrl.isEmpty()) return null
        val body = JSONObject()
            .put("url", rawUrl)
            .put("ep", config.optString("ep").trim())
            .toString()
        val response = requestOrNull { pages.postJson("$origin$parseUrl", body, shellUrl) } ?: return null
        val json = runCatching { JSONObject(response) }.getOrNull() ?: return null
        if (json.optInt("code") != 200) return null
        val streamUrl = json.optString("url").trim()
        if (streamUrl.isEmpty()) return null
        return probeOrNull(pages, streamUrl, null)
            ?: probeOrNull(pages, streamUrl, shellUrl)
            ?: probeOrNull(pages, streamUrl, request.episodeUrl)
    }

    /** 拼播放器壳页地址：参数原样透传（与页面脚本拼法一致） */
    private fun ydShellUrl(origin: String, player: JSONObject, encUrl: String): String? {
        val id = player.optString("id").trim()
        val nid = player.optString("nid").trim()
        if (id.isEmpty() || nid.isEmpty()) return null
        val next = player.optString("link_next").trim()
        return "$origin$YD_SHELL_PATH?url=$encUrl&next=$next&id=$id&nid=$nid"
    }

    /** 壳页内联的 `window.LIBVIO_CFG = {...}` 里的配置对象（含 parseUrl / rawUrl / ep） */
    private fun parseLibvioConfig(html: String): JSONObject? {
        val markerIndex = html.indexOf(LIBVIO_CFG_MARKER)
        if (markerIndex < 0) return null
        val assignIndex = html.indexOf('=', markerIndex + LIBVIO_CFG_MARKER.length)
        if (assignIndex < 0) return null
        val start = html.indexOf('{', assignIndex)
        if (start < 0) return null
        val end = matchingBraceEnd(html, start) ?: return null
        return runCatching { JSONObject(html.substring(start, end + 1)) }.getOrNull()
    }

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

    private fun originOf(url: String): String? {
        val httpUrl = url.toHttpUrlOrNull() ?: return null
        val defaultPort = if (httpUrl.scheme == "https") 443 else 80
        val portPart = if (httpUrl.port == defaultPort) "" else ":${httpUrl.port}"
        return "${httpUrl.scheme}://${httpUrl.host}$portPart"
    }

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

    private companion object {
        const val STEP_PARSE_API = "parseApi"
        const val PLAYER_YD = "yd189"
        const val AUTH_USER_PATH = "/auth/api/user.php?action=me&lite=1"
        const val YD_SHELL_PATH = "/vid/yd.php"
        const val LIBVIO_CFG_MARKER = "window.LIBVIO_CFG"
    }
}
