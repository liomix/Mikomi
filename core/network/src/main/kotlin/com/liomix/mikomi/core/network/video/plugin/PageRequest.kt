package com.liomix.mikomi.core.network.video.plugin

/**
 * 一次插件源页面请求。
 *
 * 传输层不自己决定 User-Agent / Referer / Cookie：这些由数据层的 PlaybackHeaders 统一构造后传进来，
 * 保证「抓页、探流、交给播放器」三处用的是同一份头。
 *
 * @param url 请求地址（绝对地址）
 * @param headers 完整请求头；客户端原样发送，不额外补头
 */
data class PageRequest(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
)
