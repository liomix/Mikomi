package com.liomix.mikomi.core.data.source.video.plugin.stream.sites

import android.util.Base64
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
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException

/**
 * 去看吧（k9dm.com / 11kt.net 同构镜像，规则 engine = "k9dm"）的出流链：
 * 播放页的 `#fed-play-iframe` 把直链放在 `data-play` 里：前 3 位是干扰前缀，余下是标准 base64；
 * 解出来是 m3u8 / mp4 就直接探流。需要登录（data-lock / data-code）或不是直链形态时交给网页嗅探。
 */
@Singleton
class K9dmStreamResolver @Inject constructor() : StreamResolver {

    override val engineId: String = "k9dm"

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
            reason = "k9dm 播放页的 data-play 没有解出可播直链（可能需要登录或换了播放器），交给网页嗅探",
            steps = listOf(step),
        )
    }

    private suspend fun tryPlaySource(request: StreamRequest, pages: PageSession): VideoStream? {
        val html = requestOrNull { pages.html(request.episodeUrl) } ?: return null
        val iframe = parseIframe(html) ?: return null
        if (iframe.lock == "1" || iframe.code != "1") return null
        val streamUrl = decodePlay(iframe.play, decode = iframe.pass != "0") ?: return null
        if (!streamUrl.startsWith("http")) return null
        if (!streamUrl.contains(".m3u8") && !streamUrl.contains(".mp4")) return null
        return probeOrNull(pages, streamUrl, request.episodeUrl) ?: probeOrNull(pages, streamUrl, null)
    }

    /** 取 `#fed-play-iframe` 标签并解析出播放器用到的 data-* 属性 */
    private fun parseIframe(html: String): PlayIframe? {
        val tag = IFRAME.find(html)?.value ?: return null
        return PlayIframe(
            lock = attr(tag, "data-lock") ?: "0",
            pass = attr(tag, "data-pass") ?: "1",
            code = attr(tag, "data-code") ?: "1",
            play = attr(tag, "data-play").orEmpty(),
        )
    }

    private fun attr(tag: String, name: String): String? =
        Regex("""\b${Regex.escape(name)}\s*=\s*["']([^"']*)["']""").find(tag)?.groupValues?.getOrNull(1)

    /** 站点脚本的 `fed.base64.decode`：去掉非 base64 字符与前 3 位干扰前缀，再按 UTF-8 解 */
    private fun decodePlay(raw: String, decode: Boolean): String? {
        if (!decode) return raw.trim().takeIf { it.isNotEmpty() }
        return runCatching {
            val cleaned = raw.replace(NON_BASE64, "")
            if (cleaned.length <= PREFIX_LENGTH) return null
            String(Base64.decode(cleaned.substring(PREFIX_LENGTH), Base64.DEFAULT), Charsets.UTF_8).trim()
        }.getOrNull()?.takeIf { it.isNotEmpty() }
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

    private data class PlayIframe(
        val lock: String,
        val pass: String,
        val code: String,
        val play: String,
    )

    private companion object {
        const val STEP_PLAY_SOURCE = "playSource"
        const val PREFIX_LENGTH = 3
        val IFRAME = Regex("""<iframe[^>]*\bid=["']fed-play-iframe["'][^>]*>""", RegexOption.IGNORE_CASE)
        val NON_BASE64 = Regex("""[^A-Za-z0-9+/=]""")
    }
}
