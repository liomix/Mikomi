package com.liomix.mikomi.core.network.video.plugin

import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * 页面 `fetchPage` 收到非 2xx 状态码时抛出。数据层据此把失败归为 HttpError 而不是 NetworkError。
 */
class HttpStatusException(
    val statusCode: Int,
    val url: String,
) : IOException("HTTP $statusCode: $url")

/** 一次抓页的状态码与响应体：非 2xx 也保留正文，供读取站点验证挑战页 */
data class PageFetchResult(
    val statusCode: Int,
    val body: String,
) {
    val isSuccessful: Boolean
        get() = statusCode in 200..299
}

/**
 * 插件源的原始 HTTP 入口：抓页面与探流共用同一份会话 Cookie，其余什么都不决定。
 *
 * 两条路各用一个派生客户端（共享连接池与 CookieJar）：
 * - 抓页 callTimeout 15s：站点多在墙外，默认超时叠上重定向能拖到半分钟；
 * - 探流 callTimeout 10s：只为看一眼响应头与开头 2KB，不该让出流卡在慢 CDN 上。
 *
 * 请求头完全由调用方传入（PlaybackHeaders 唯一构造点），这里不补 UA / Referer / Accept；
 * 只有探流会临时加 Range（416 时去掉 Range 重试一次），它不进返回的 requestHeaders。
 */
class PageClient(baseClient: OkHttpClient) {

    private val cookieJar = PageCookieJar()

    private val pageClient: OkHttpClient = baseClient.newBuilder()
        .callTimeout(PAGE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .cookieJar(cookieJar)
        .build()

    private val probeClient: OkHttpClient = baseClient.newBuilder()
        .callTimeout(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .cookieJar(cookieJar)
        .build()

    /** 测延迟专用：超时压短，量不到就当没有，不能让慢线路拖住整个探源 */
    private val latencyClient: OkHttpClient = baseClient.newBuilder()
        .callTimeout(LATENCY_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .cookieJar(cookieJar)
        .build()

    /**
     * 抓一个页面，返回响应体字符串；非 2xx 抛 [HttpStatusException]，网络错误抛 [IOException]。
     *
     * 遇到 CDN 的 JS-PoW 挑战（403 + `x-cdn-challenge: js-pow`）时在本层算出 `__cdn_pow` Cookie、
     * 重试一次拿回正常页面；挑战解析失败按原 403 抛出。
     */
    suspend fun fetchPage(request: PageRequest): String = withContext(Dispatchers.IO) {
        executePage(request).use { first ->
            if (first.code == HTTP_FORBIDDEN && first.header(HEADER_CDN_CHALLENGE) == CHALLENGE_JS_POW) {
                val pow = CdnPowChallenge.solve(first.body.string())
                val httpUrl = request.url.toHttpUrlOrNull()
                if (pow != null && httpUrl != null) {
                    cookieJar.saveFromResponse(
                        httpUrl,
                        listOf(
                            Cookie.Builder()
                                .name(CDN_POW_COOKIE)
                                .value(pow)
                                .hostOnlyDomain(httpUrl.host)
                                .path("/")
                                .build(),
                        ),
                    )
                    return@withContext executePage(request).use { second ->
                        if (!second.isSuccessful) throw HttpStatusException(second.code, request.url)
                        second.body.string()
                    }
                }
                throw HttpStatusException(first.code, request.url)
            }
            if (!first.isSuccessful) throw HttpStatusException(first.code, request.url)
            first.body.string()
        }
    }

    /**
     * 抓页并保留状态码：非 2xx 不抛，返回状态码与正文。
     *
     * 只用于读取站点的人机验证挑战页（如 403 返回的验证脚本页）；正常抓页仍走 [fetchPage]。
     */
    suspend fun fetchPageWithStatus(request: PageRequest): PageFetchResult = withContext(Dispatchers.IO) {
        executePage(request).use { response ->
            PageFetchResult(statusCode = response.code, body = response.body.string())
        }
    }

    private fun executePage(request: PageRequest): Response =
        pageClient.newCall(
            Request.Builder()
                .url(request.url)
                .apply { request.headers.forEach { (name, value) -> header(name, value) } }
                .get()
                .build(),
        ).execute()

    /**
     * POST 一个 JSON 请求并返回响应体字符串（站点解析接口用）；非 2xx 抛 [HttpStatusException]，网络错误抛 [IOException]。
     *
     * 请求头由调用方传入（UA / Referer 等），这里只兜底补 JSON 的 `Content-Type`，不自行加 Referer。
     */
    suspend fun postJson(url: String, json: String, headers: Map<String, String>): String =
        postBody(url, json, JSON_MEDIA_TYPE, JSON_CONTENT_TYPE, headers)

    /** POST 一个 `application/x-www-form-urlencoded` 表单（站点播放接口用），其余口径同 [postJson] */
    suspend fun postForm(url: String, form: String, headers: Map<String, String>): String =
        postBody(url, form, FORM_MEDIA_TYPE, FORM_CONTENT_TYPE, headers)

    private suspend fun postBody(
        url: String,
        body: String,
        mediaType: MediaType,
        contentType: String,
        headers: Map<String, String>,
    ): String = withContext(Dispatchers.IO) {
        val requestHeaders = buildMap {
            if (headers.keys.none { it.equals("Content-Type", ignoreCase = true) }) {
                put("Content-Type", contentType)
            }
            putAll(headers)
        }
        val httpRequest = Request.Builder()
            .url(url)
            .apply { requestHeaders.forEach { (name, value) -> header(name, value) } }
            .post(body.toRequestBody(mediaType))
            .build()
        pageClient.newCall(httpRequest).execute().use { response ->
            if (!response.isSuccessful) throw HttpStatusException(response.code, url)
            response.body.string()
        }
    }

    /**
     * 探一次流地址：带 `Range` 只读开头 2KB，不为了验证下载整部片子。
     *
     * 部分服务器不认 Range 返回 416：去掉 Range 重试一次，仍由调用方按状态码判定；
     * 其余状态码原样返回（200 / 206 视为成功）。网络错误抛 [IOException]。
     *
     * @param url 流地址
     * @param headers 基础请求头（UA / Referer 等）；会话 Cookie 会自动合入
     */
    suspend fun probeStream(url: String, headers: Map<String, String>): StreamProbeResult =
        withContext(Dispatchers.IO) {
            val effectiveHeaders = headers.withSessionCookie(url)
            val first = executeProbe(url, effectiveHeaders, includeRange = true)
            if (first.statusCode == HTTP_RANGE_NOT_SATISFIABLE) {
                executeProbe(url, effectiveHeaders, includeRange = false)
            } else {
                first
            }
        }

    private fun executeProbe(
        url: String,
        headers: Map<String, String>,
        includeRange: Boolean,
    ): StreamProbeResult {
        val httpRequest = Request.Builder()
            .url(url)
            .apply {
                headers.forEach { (name, value) -> header(name, value) }
                if (includeRange) header("Range", "bytes=0-${PROBE_BYTES - 1}")
            }
            .get()
            .build()
        probeClient.newCall(httpRequest).execute().use { response ->
            val sample = if (response.isSuccessful) readHead(response.body.byteStream()) else ""
            return StreamProbeResult(
                statusCode = response.code,
                contentType = response.header("Content-Type"),
                sample = sample,
                requestHeaders = headers,
            )
        }
    }

    /**
     * 量一次线路首集页的响应耗时：HEAD 只等响应头到达就关连接，不下载正文。
     * 非 2xx 也算量到了（响应到了就有延迟意义）；网络层失败抛 IOException，由调用方决定忽略。
     *
     * 第一次请求可能撞上冷连接（DNS + TCP + TLS），会把建连耗时当成线路延迟而普遍偏大 →
     * 第一次不够快时再量一次，取两次里更快的那次（复用了连接，更接近实际响应耗时）。
     */
    suspend fun measureLatency(url: String, headers: Map<String, String>): Long =
        withContext(Dispatchers.IO) {
            val httpRequest = Request.Builder()
                .url(url)
                .apply { headers.forEach { (name, value) -> header(name, value) } }
                .head()
                .build()
            fun attempt(): Long {
                val startedAt = System.nanoTime()
                latencyClient.newCall(httpRequest).execute().use { }
                return (System.nanoTime() - startedAt) / 1_000_000L
            }
            fun attemptOrNull(): Long? = try {
                attempt()
            } catch (e: IOException) {
                null
            }

            val first = attemptOrNull()
            if (first != null && first <= FAST_MS) return@withContext first
            val second = attemptOrNull()
            listOfNotNull(first, second).minOrNull()
                ?: throw IOException("latency unavailable: $url")
        }

    /** 当前会话里对 [url] 有效的 `Cookie` 头；WebView 嗅探候选没带 Cookie 时作兜底 */
    fun sessionCookieFor(url: String): String? = cookieJar.headerFor(url)

    /** 会话 Cookie 合入请求头：同名键先移除，避免与调用方传入的 Cookie 重复 */
    private fun Map<String, String>.withSessionCookie(url: String): Map<String, String> {
        val cookie = cookieJar.headerFor(url) ?: return this
        return buildMap {
            forEach { (name, value) ->
                if (!name.equals("Cookie", ignoreCase = true)) put(name, value)
            }
            put("Cookie", cookie)
        }
    }

    /** 读响应体开头固定字节数；服务器不支持 Range 时会一直读，所以自己封顶 */
    private fun readHead(input: InputStream): String {
        val buffer = ByteArray(PROBE_BYTES)
        var total = 0
        input.use { stream ->
            while (total < buffer.size) {
                val read = stream.read(buffer, total, buffer.size - total)
                if (read <= 0) break
                total += read
            }
        }
        return String(buffer, 0, total, Charsets.ISO_8859_1)
    }

    private companion object {
        const val PAGE_TIMEOUT_SECONDS = 15L
        const val PROBE_TIMEOUT_SECONDS = 10L
        const val LATENCY_TIMEOUT_SECONDS = 2L
        /** 第一次就很快时不用再补一次：冷连接之外还有这种正常情况 */
        const val FAST_MS = 300L
        const val PROBE_BYTES = 2048
        const val HTTP_FORBIDDEN = 403
        const val HTTP_RANGE_NOT_SATISFIABLE = 416
        const val HEADER_CDN_CHALLENGE = "x-cdn-challenge"
        const val CHALLENGE_JS_POW = "js-pow"
        const val CDN_POW_COOKIE = "__cdn_pow"
        const val JSON_CONTENT_TYPE = "application/json"
        val JSON_MEDIA_TYPE = JSON_CONTENT_TYPE.toMediaType()
        const val FORM_CONTENT_TYPE = "application/x-www-form-urlencoded; charset=UTF-8"
        val FORM_MEDIA_TYPE = FORM_CONTENT_TYPE.toMediaType()
    }
}
