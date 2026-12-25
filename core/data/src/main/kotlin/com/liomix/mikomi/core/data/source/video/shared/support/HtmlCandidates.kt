package com.liomix.mikomi.core.data.source.video.shared.support

import com.liomix.mikomi.core.data.source.video.shared.VideoStreamSniffer
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * 从 HTML 里捞「可能的播放地址」的共用工具，按可信度排序：
 * 1. `.m3u8` / `.mp4` 字面量；
 * 2. `<video src>` / `<source src>`；
 * 3. 播放器配置里的 `url:` / `source:` / `video:`（额外要求长得像地址）。
 *
 * 它只是廉价前置：能直链就省掉一次 WebView，不可靠时交给站点 resolver 自己的后续步骤。
 */
object HtmlCandidates {

    /** 一条线路最多试这么多个候选：再多就不是解析而是瞎猜 */
    const val MAX_CANDIDATES = 4

    /** 播放页里第一个 `<iframe>` / `<frame>` 的绝对地址；没有返回 null */
    fun iframeIn(html: String, pageUrl: String): String? =
        IFRAME_REGEX.find(html)?.groupValues?.getOrNull(1)?.let { resolveUrl(pageUrl, it) }

    /** 按可信度从高到低给出候选地址（已解析为绝对地址并去掉广告 / 静态资源） */
    fun from(html: String, baseUrl: String): List<String> = buildList {
        STREAM_LITERAL_REGEX.findAll(html).forEach { match ->
            resolveUrl(baseUrl, unescape(match.groupValues[1]))
                ?.takeIf(::isPlayableAddress)
                ?.let(::add)
        }
        MEDIA_TAG_SRC_REGEX.findAll(html).forEach { match ->
            resolveUrl(baseUrl, unescape(match.groupValues[1]))
                ?.takeIf(::isPlayableAddress)
                ?.let(::add)
        }
        PLAYER_URL_REGEX.findAll(html).forEach { match ->
            val raw = unescape(match.groupValues[1])
            val looksLikeAddress = raw.contains("://") ||
                raw.contains(".m3u8", ignoreCase = true) ||
                raw.contains(".mp4", ignoreCase = true)
            if (looksLikeAddress) {
                resolveUrl(baseUrl, raw)?.takeIf(::isPlayableAddress)?.let(::add)
            }
        }
    }.distinct()

    /** 这个地址有没有可能是视频流（广告与静态资源一律不算） */
    fun isPlayableAddress(url: String): Boolean =
        !VideoStreamSniffer.isStaticAsset(url) && !VideoStreamSniffer.isAd(url)

    /** 还原 JS 字符串转义与 HTML 实体：`\\/`、`\\u002F`、`&amp;` */
    private fun unescape(raw: String): String = raw
        .replace("\\/", "/")
        .replace("\\u002F", "/", ignoreCase = true)
        .replace("&amp;", "&")
        .trim()

    private val IFRAME_REGEX = Regex("""<i?frame[^>]*\bsrc\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    private val STREAM_LITERAL_REGEX =
        Regex("""["'](?!blob:|data:)([^"'\s<>]+?\.(?:m3u8|mp4)(?:\?[^"'\s<>]*)?)["']""", RegexOption.IGNORE_CASE)

    private val MEDIA_TAG_SRC_REGEX =
        Regex("""<(?:video|source)[^>]*\bsrc\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    private val PLAYER_URL_REGEX =
        Regex("""\b(?:url|source|video)\b\s*[:=]\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
}

/**
 * 把相对地址拼成绝对地址：用 OkHttp 的 `HttpUrl.resolve`，语义与浏览器一致
 * （`//host/x`、缺尾斜杠、中文路径都不用手写特判）。
 */
internal fun resolveUrl(baseUrl: String?, raw: String?): String? {
    val href = raw?.trim().orEmpty()
    if (href.isEmpty()) return null
    if (href.startsWith("http://") || href.startsWith("https://")) return href
    val base = baseUrl?.toHttpUrlOrNull() ?: return null
    return base.resolve(href)?.toString()
}
