package com.liomix.mikomi.core.data.source.video.shared

import com.liomix.mikomi.core.model.video.VideoStreamKind

/**
 * 「一次请求算不算视频流」的统一判据：静态候选、探流结果与 WebView 嗅探都用这一份。
 *
 * 只做纯字符串判断，不碰网络、不认识具体站点。
 */
object VideoStreamSniffer {

    /** 静态资源后缀：海报、脚本、样式、字体、文档，探到 200 也绝不是播放地址 */
    private val STATIC_SUFFIXES: List<String> = listOf(
        ".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg", ".ico", ".bmp",
        ".css", ".js", ".json", ".xml", ".woff", ".woff2", ".ttf",
        ".html", ".htm", ".wasm",
    )

    /** 广告域名 / 路径特征：广告本身也是 m3u8/mp4，形态上与正片一模一样，只能按特征挡 */
    private val AD_MARKERS: List<String> = listOf(
        "googleads", "googlesyndication", "doubleclick", "adtrafficquality",
        "adkwai", "prestrain", "/ad/", "adserver", "adsystem",
    )

    /** 一眼就能认成视频的后缀：`.m3u8` 最可信，其余是常见容器 */
    private val VIDEO_SUFFIXES: List<String> = listOf(".m3u8", ".mp4", ".flv", ".mkv")

    /** 这个地址是不是静态资源（图片 / 脚本 / 样式 / 字体 / 文档） */
    fun isStaticAsset(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return STATIC_SUFFIXES.any { path.endsWith(it) }
    }

    /** 这个地址是不是广告（不管形态多像视频都挡掉） */
    fun isAd(url: String): Boolean {
        val lower = url.lowercase()
        return AD_MARKERS.any { lower.contains(it) }
    }

    /**
     * 网络层抓到的一次请求像不像视频流。
     *
     * 明确后缀直接可信；没有后缀的 CDN 地址只能靠 `Range` 认——
     * 播放器取片段一定带 `Range: bytes=...`，图片 / 脚本从不带。
     */
    fun looksLikeVideo(url: String, requestHeaders: Map<String, String>): Boolean {
        if (isAd(url)) return false
        val lower = url.lowercase()
        val path = lower.substringBefore('?').substringBefore('#')
        if (VIDEO_SUFFIXES.any { path.endsWith(it) }) return true
        val range = requestHeaders.entries
            .firstOrNull { it.key.equals("Range", ignoreCase = true) }
            ?.value
            ?: return false
        if (!range.startsWith("bytes=", ignoreCase = true)) return false
        return !isStaticAsset(lower)
    }

    /** 按地址猜流类型；猜不出时交给播放器自行嗅探（[VideoStreamKind.Other]） */
    fun kindOf(url: String): VideoStreamKind {
        val lower = url.lowercase()
        return when {
            lower.contains(".m3u8") -> VideoStreamKind.Hls
            lower.contains(".mp4") -> VideoStreamKind.Mp4
            else -> VideoStreamKind.Other
        }
    }
}
