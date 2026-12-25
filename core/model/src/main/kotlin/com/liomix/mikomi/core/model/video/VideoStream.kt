package com.liomix.mikomi.core.model.video

/**
 * 一条验证过、可以直接交给播放器的流。
 *
 * 播放层与嗅探复核最终都落到这一种类型上，不再关心它是静态探出来的还是 WebView 截到的。
 *
 * @param url 流地址
 * @param kind 流类型，决定播放器用哪套解封装
 * @param headers 播放器请求这条流时必须带的头（User-Agent / Referer / Cookie 等）；
 *   站点按 Referer 判盗链、按 Cookie 判会话，缺一样就是 403
 */
data class VideoStream(
    val url: String,
    val kind: VideoStreamKind,
    val headers: Map<String, String> = emptyMap(),
)

enum class VideoStreamKind {
    /** HLS 播放列表（`.m3u8`），需要播放器的 HLS 模块 */
    Hls,

    /** 直链 mp4 */
    Mp4,

    /** 认不出类型但确实是流，交给播放器自行识别 */
    Other,
}
