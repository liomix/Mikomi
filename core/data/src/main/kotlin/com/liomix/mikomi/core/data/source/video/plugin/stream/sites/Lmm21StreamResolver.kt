package com.liomix.mikomi.core.data.source.video.plugin.stream.sites

import android.util.Base64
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
import java.net.URLEncoder
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject

/**
 * lmm21（路漫漫）自己的出流链与搜索解锁（规则 engine = "lmm21"）：
 * 1. 搜索页被前置验证拦下时，先 POST `index.php/ajax/smart_verify`（md5(ts + 站点密钥)）让会话拿到通行证；
 * 2. 播放页 `player_aaaa` 取 `from / url`，目前只原生解 vxdev 线路：
 *    抓 yunbox 壳页拿 `vid / t / token / act / play`，token 解出 `getc(token)` 后 POST `vxdev.php` 取直链再探；
 * 3. 其它线路（tudou 等）或任一环失败 → Web 计划交给网页嗅探。
 */
@Singleton
class Lmm21StreamResolver @Inject constructor(
    private val pageClient: PageClient,
) : StreamResolver, SearchGate {

    override val engineId: String = "lmm21"

    override fun isChallenge(html: String): Boolean = VERIFY_SCRIPT_MARKER in html

    override suspend fun unlock(rule: VideoRuleDocument, pageUrl: String): Boolean {
        val base = rule.baseUrl.trimEnd('/')
        val ts = System.currentTimeMillis() / MILLIS_PER_SECOND
        val form = "smart_token=${md5Hex("$ts$SMART_VERIFY_SECRET")}&ts=$ts"
        val headers = PlaybackHeaders.page(PlaybackHeaders.resolveUserAgent(rule.userAgent), pageUrl)
        val response = requestOrNull {
            pageClient.postForm("$base$SMART_VERIFY_PATH", form, headers)
        } ?: return false
        return runCatching { JSONObject(response).optInt("code") == 1 }.getOrDefault(false)
    }

    override suspend fun resolve(request: StreamRequest, pages: PageSession): VideoStreamPlan {
        val started = System.nanoTime()
        val stream = tryVxdev(request, pages)
        val step = PlanStep(
            name = STEP_VXDEV,
            result = if (stream != null) PlanStepResult.Matched else PlanStepResult.Missed,
            durationMs = elapsedMillisSince(started),
            host = stream?.let { PlaybackHeaders.hostOf(it.url) },
        )
        if (stream != null) return VideoStreamPlan.Native(stream, listOf(step))
        return VideoStreamPlan.Web(
            pageUrl = request.episodeUrl,
            userAgent = pages.userAgent,
            reason = "lmm21 的 vxdev 线路原生解析没有拿到可播流，其余线路交给网页嗅探",
            steps = listOf(step),
        )
    }

    private suspend fun tryVxdev(request: StreamRequest, pages: PageSession): VideoStream? {
        val playHtml = requestOrNull { pages.html(request.episodeUrl) } ?: return null
        val config = PlayerConfig.config(playHtml) ?: return null
        if (!PLAYER_VXDEV.equals(config.optString("from").trim(), ignoreCase = true)) return null
        val vid = config.optString("url").trim()
        if (vid.isEmpty()) return null

        val boxUrl = boxUrlOf(vid, request.episodeUrl) ?: return null
        val boxHtml = requestOrNull { pages.html(boxUrl, request.episodeUrl) } ?: return null
        val box = parseBox(boxHtml) ?: return null
        val token = decryptToken(box.token) ?: return null
        val form = listOf(
            "vid" to box.vid,
            "t" to box.t,
            "token" to token,
            "act" to box.act,
            "play" to box.play,
        ).joinToString("&") { (key, value) -> "$key=${URLEncoder.encode(value, Charsets.UTF_8.name())}" }

        val response = requestOrNull { pages.postForm(VXDEV_API, form, boxUrl) } ?: return null
        val json = runCatching { JSONObject(response) }.getOrNull() ?: return null
        if (json.optInt("code") != 200) return null
        val streamUrl = json.optString("url").trim()
        if (streamUrl.isEmpty()) return null
        val streamReferer = if (json.optString("referer") == REFERER_NEVER) null else boxUrl
        return probeOrNull(pages, streamUrl, streamReferer)
    }

    private fun boxUrlOf(vid: String, episodeUrl: String): String? =
        BOX_URL.toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("type", PLAYER_VXDEV)
            ?.addQueryParameter("vid", vid)
            ?.addQueryParameter("referer", episodeUrl)
            ?.build()
            ?.toString()

    private fun parseBox(html: String): BoxParams? {
        val vid = pageVar(html, "vid") ?: return null
        val t = pageVar(html, "t") ?: return null
        val token = pageVar(html, "token") ?: return null
        val act = pageVar(html, "act") ?: return null
        val play = pageVar(html, "play") ?: return null
        return BoxParams(vid = vid, t = t, token = token, act = act, play = play)
    }

    /** 壳页里 `var name = "value"` 取字符串值 */
    private fun pageVar(html: String, name: String): String? =
        Regex("""var\s+$name\s*=\s*"([^"]*)"""").find(html)
            ?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * `getc(token)`：token 是 base64 的 AES-128-CBC/PKCS7 密文，解密后就是提交用的 32 位 hex 串。
     * 密钥与 IV 是壳页脚本里写死的两段 16 字节常量。
     */
    private fun decryptToken(token: String): String? = runCatching {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(TOKEN_AES_KEY, "AES"), IvParameterSpec(TOKEN_AES_IV))
        String(cipher.doFinal(Base64.decode(token, Base64.DEFAULT)), Charsets.UTF_8).trim()
    }.getOrNull()?.takeIf { it.isNotEmpty() }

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

    private suspend fun probeOrNull(pages: PageSession, url: String, referer: String?): VideoStream? =
        try {
            pages.probe(url, referer)
        } catch (e: VideoSourceException) {
            null
        }

    private data class BoxParams(
        val vid: String,
        val t: String,
        val token: String,
        val act: String,
        val play: String,
    )

    private companion object {
        const val STEP_VXDEV = "vxdev"
        const val PLAYER_VXDEV = "vxdev"
        const val REFERER_NEVER = "never"
        const val BOX_URL = "https://yun.92cj.com/yunbox/"
        const val VXDEV_API = "https://yun.92cj.com/yunbox/vxdev.php"
        const val SMART_VERIFY_PATH = "/index.php/ajax/smart_verify"
        const val SMART_VERIFY_SECRET = "Lmm2026@VipS3cr3t!Kx9PqZ"
        const val VERIFY_SCRIPT_MARKER = "/statics/js/verify.js"
        const val MILLIS_PER_SECOND = 1000L
        val TOKEN_AES_KEY = hexBytes("265f4d5026477a465375384d5f6a6b70")
        val TOKEN_AES_IV = hexBytes("347763794967682b23674b4476285243")
    }
}

private fun hexBytes(hex: String): ByteArray =
    ByteArray(hex.length / 2) { index -> hex.substring(index * 2, index * 2 + 2).toInt(16).toByte() }
