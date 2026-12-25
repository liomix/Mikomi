package com.liomix.mikomi.core.data.source.video.shared

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * 请求头的唯一构造点：抓页、探流、嗅探回放与交给播放器的头都从这里出。
 *
 * UA 用规则声明的值，没写就统一用桌面 UA（移动 UA 会被这类站点 302 到下载页）；
 * Referer 与 Cookie 由调用方按请求语义给。传输层不再自行补头，避免「抓页一套、播放一套」。
 */
object PlaybackHeaders {

    /** 桌面 UA：移动版页面常把搜索结果换成 JS 渲染，也常把非桌面 UA 跳去下载页 */
    const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private const val HTML_ACCEPT = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
    private const val ACCEPT_LANGUAGE = "zh-CN,zh;q=0.9,en;q=0.8"

    /** 规则里的 UA 为空时回落桌面 UA；永远返回可用的非空值 */
    fun resolveUserAgent(ruleUserAgent: String): String =
        ruleUserAgent.trim().ifEmpty { DESKTOP_USER_AGENT }

    /** 抓页请求头：UA + 浏览器 Accept / 语言 + Referer */
    fun page(userAgent: String, referer: String?): Map<String, String> = buildMap {
        put("User-Agent", resolveUserAgent(userAgent))
        put("Accept", HTML_ACCEPT)
        put("Accept-Language", ACCEPT_LANGUAGE)
        referer?.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
    }

    /** 播放 / 探流请求头：UA + Referer + Cookie（空值不落头） */
    fun playback(
        userAgent: String,
        referer: String?,
        cookie: String? = null,
    ): Map<String, String> = buildMap {
        put("User-Agent", resolveUserAgent(userAgent))
        referer?.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
        cookie?.takeIf { it.isNotBlank() }?.let { put("Cookie", it) }
    }

    /** 大小写不敏感地取一个请求头的值；空白视为没有 */
    fun value(headers: Map<String, String>, name: String): String? =
        headers.entries
            .firstOrNull { it.key.equals(name, ignoreCase = true) }
            ?.value
            ?.takeIf { it.isNotBlank() }

    /** 诊断用的主机名（PlanStep 只记 host，不记完整 URL 参数） */
    fun hostOf(url: String): String? = url.toHttpUrlOrNull()?.host
}
