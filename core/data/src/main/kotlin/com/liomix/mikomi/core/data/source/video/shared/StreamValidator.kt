package com.liomix.mikomi.core.data.source.video.shared

import com.liomix.mikomi.core.model.video.CandidateOrigin
import com.liomix.mikomi.core.model.video.StreamCandidate
import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.model.video.VideoSourceException
import com.liomix.mikomi.core.model.video.VideoStream
import com.liomix.mikomi.core.model.video.VideoStreamKind
import com.liomix.mikomi.core.network.video.plugin.StreamProbeResult

/**
 * 出流的唯一组装点：把「原始探流回包」或「嗅探候选」判成 [VideoStream]，两条路径共用。
 *
 * 判据来自 [VideoStreamSniffer] 与 [PlaybackHeaders]，这里只做组合与拒绝非视频内容；
 * 各源 resolver 与嗅探会话都不自己判 kind、不自己拼头。
 */
object StreamValidator {

    /**
     * 探流回包 → 可播流。
     *
     * 非 2xx、图片 / 网页 / JSON / 脚本一律拒：它们探起来都是「拿到了内容」，
     * 交给播放器却只会黑屏加一个看不懂的解码错误。
     */
    fun toStream(url: String, probe: StreamProbeResult): VideoStream {
        if (!probe.isSuccessful) {
            throw VideoSourceException(
                VideoFailureReason.StreamUnreachable,
                "HTTP ${probe.statusCode}",
            )
        }
        val contentType = probe.contentType.orEmpty().lowercase()
        val head = probe.sample.trimStart()
        val kind = when {
            head.startsWith("#EXTM3U") || contentType.contains("mpegurl") -> VideoStreamKind.Hls
            contentType.startsWith("video/") || url.contains(".mp4", ignoreCase = true) -> VideoStreamKind.Mp4
            isPagePart(contentType) -> throw VideoSourceException(
                VideoFailureReason.StreamUnreachable,
                "返回的是 ${contentType.ifBlank { "非视频内容" }}，不是视频流",
            )
            else -> VideoStreamKind.Other
        }
        return VideoStream(url = url, kind = kind, headers = probe.requestHeaders)
    }

    /**
     * 嗅探候选 → 可播流；不像视频时返回 null（调用方忽略这次候选）。
     *
     * 来源不同口径不同：网络层拦到的请求按 [VideoStreamSniffer.looksLikeVideo] 判；
     * 页面脚本自报的地址可能没后缀也没 Range，但页面已替我们确认过，只挡广告与静态资源。
     * 头按「候选请求头 > 页面兜底」补齐，Cookie 先取候选自带的，再用会话 Cookie 兜底。
     */
    fun sniffed(
        candidate: StreamCandidate,
        pageUrl: String,
        fallbackUserAgent: String,
        sessionCookie: String? = null,
    ): VideoStream? {
        val accepted = when (candidate.origin) {
            CandidateOrigin.Page ->
                !VideoStreamSniffer.isAd(candidate.url) && !VideoStreamSniffer.isStaticAsset(candidate.url)

            CandidateOrigin.Network ->
                VideoStreamSniffer.looksLikeVideo(candidate.url, candidate.headers)
        }
        if (!accepted) return null
        val headers = PlaybackHeaders.playback(
            userAgent = PlaybackHeaders.value(candidate.headers, "User-Agent") ?: fallbackUserAgent,
            referer = PlaybackHeaders.value(candidate.headers, "Referer") ?: pageUrl,
            cookie = candidate.cookie?.takeIf { it.isNotBlank() } ?: sessionCookie,
        )
        return VideoStream(
            url = candidate.url,
            kind = VideoStreamSniffer.kindOf(candidate.url),
            headers = headers,
        )
    }

    /** 这些 Content-Type 是页面零件（网页 / 图片 / 文本 / JSON / 脚本 / XML），不是流 */
    private fun isPagePart(contentType: String): Boolean =
        contentType.contains("html") ||
            contentType.startsWith("image/") ||
            contentType.startsWith("text/") ||
            contentType.contains("json") ||
            contentType.contains("javascript") ||
            contentType.contains("xml")
}
