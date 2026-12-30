package com.liomix.mikomi.core.data.source.video.plugin.stream.sites

import com.liomix.mikomi.core.data.source.video.StreamRequest
import com.liomix.mikomi.core.data.source.video.elapsedMillisSince
import com.liomix.mikomi.core.data.source.video.plugin.rule.VideoRuleDocument
import com.liomix.mikomi.core.data.source.video.plugin.stream.PageSession
import com.liomix.mikomi.core.data.source.video.plugin.stream.SearchGate
import com.liomix.mikomi.core.data.source.video.plugin.stream.StreamResolver
import com.liomix.mikomi.core.data.source.video.shared.PlaybackHeaders
import com.liomix.mikomi.core.data.source.video.shared.support.PlayerConfig
import com.liomix.mikomi.core.model.video.PlanStep
import com.liomix.mikomi.core.model.video.PlanStepResult
import com.liomix.mikomi.core.model.video.VideoSourceException
import com.liomix.mikomi.core.model.video.VideoStream
import com.liomix.mikomi.core.model.video.VideoStreamPlan
import com.liomix.mikomi.core.network.video.plugin.PageClient
import com.liomix.mikomi.core.network.video.plugin.PageRequest
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * 樱空（skr.skr3.cc:666，规则 engine = "skr"）：
 * 1. 搜索页 / 播放页被 403 人机验证页拦下（`/renji_<hash>.js`）；脚本里给出 `key / value / type`
 *    与验证接口 `/<hash>_yanzheng_ip.php`：把 `value` 逐字符取 charCode 拼接后 MD5，
 *    GET 验证接口换会话 Cookie，再重试目标页即可（[SearchGate] 由引擎与 [PageSession] 共用）；
 * 2. 播放页 `player_aaaa` 的 `url` 是 encrypt=2（base64 + urlencode），[PlayerConfig.decode] 解出 m3u8 后探流；
 * 3. 解不出或探不到流 → Web 计划交给网页嗅探。
 */
@Singleton
class SkrStreamResolver @Inject constructor(
    private val pageClient: PageClient,
) : StreamResolver, SearchGate {

    override val engineId: String = "skr"

    override fun isChallenge(html: String): Boolean =
        html.contains(RENJI_PATH_MARKER) || html.contains(CHALLENGE_TITLE)

    override suspend fun unlock(rule: VideoRuleDocument, pageUrl: String): Boolean {
        val baseUrl = pageUrl.toHttpUrlOrNull() ?: return false
        val origin = "${baseUrl.scheme}://${baseUrl.host}:${baseUrl.port}"
        val headers = PlaybackHeaders.page(
            PlaybackHeaders.resolveUserAgent(rule.userAgent),
            rule.baseUrl.ifBlank { null },
        )
        val first = requestOrNull { pageClient.fetchPageWithStatus(PageRequest(pageUrl, headers)) }
            ?: return false
        if (first.isSuccessful && !isChallenge(first.body)) return true

        val scriptSrc = RENJI_SCRIPT.find(first.body)?.groupValues?.getOrNull(1) ?: return false
        val scriptUrl = baseUrl.resolve(scriptSrc)?.toString() ?: return false
        val script = requestOrNull { pageClient.fetchPage(PageRequest(scriptUrl, headers)) } ?: return false
        val key = stringVar(script, "key") ?: return false
        val value = stringVar(script, "value") ?: return false
        val type = TYPE_PARAM.find(script)?.groupValues?.getOrNull(1) ?: return false
        val verifyPath = VERIFY_PATH.find(script)?.groupValues?.getOrNull(1) ?: return false

        val hex = value.map { it.code.toString() }.joinToString("")
        val verifyUrl = "$origin$verifyPath?type=$type&key=$key&value=${md5Hex(hex)}"
        requestOrNull { pageClient.fetchPage(PageRequest(verifyUrl, headers)) } ?: return false

        val retry = requestOrNull { pageClient.fetchPageWithStatus(PageRequest(pageUrl, headers)) }
            ?: return false
        return retry.isSuccessful && !isChallenge(retry.body)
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
            reason = "skr 播放页的 player_aaaa 没有解出可播直链，交给网页嗅探",
            steps = listOf(step),
        )
    }

    private suspend fun tryPlayer(request: StreamRequest, pages: PageSession): VideoStream? {
        val html = requestOrNull { pages.html(request.episodeUrl) } ?: return null
        val streamUrl = PlayerConfig.decode(html) ?: return null
        if (!streamUrl.startsWith("http")) return null
        return probeOrNull(pages, streamUrl, null) ?: probeOrNull(pages, streamUrl, request.episodeUrl)
    }

    private fun stringVar(script: String, name: String): String? =
        Regex("""\b${Regex.escape(name)}\s*=\s*"([^"]+)"""").find(script)
            ?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }

    private fun md5Hex(value: String): String =
        MessageDigest.getInstance("MD5").digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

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
        const val RENJI_PATH_MARKER = "/renji_"
        const val CHALLENGE_TITLE = "人机验证"
        val RENJI_SCRIPT = Regex("""<script[^>]+src="([^"]*renji_[^"]+\.js[^"]*)"""")
        val TYPE_PARAM = Regex("""[?&]type=([0-9a-fA-F]+)""")
        val VERIFY_PATH = Regex("""(/[A-Za-z0-9_]+_yanzheng_ip\.php)""")
    }
}
