package com.liomix.mikomi.core.network.video.plugin

/**
 * 一次探流的原始回包：只带传输事实，不判断它是不是视频。
 * 「像不像流、是什么类型」由数据层的 StreamValidator 统一判断。
 *
 * @param statusCode 最终响应状态码（已跟随重定向）
 * @param contentType 响应头 `Content-Type` 原值；没给时为 null
 * @param sample 响应体开头最多 2KB，按 ISO-8859-1 解码（字节与字符一一对应，便于查 `#EXTM3U` / `ftyp`）
 * @param requestHeaders 这次探测实际发出的请求头（已合入会话 Cookie，不含临时加的 Range）；
 *   探测通过后原样交给播放器，保证「探测怎么发、播放就怎么发」
 */
data class StreamProbeResult(
    val statusCode: Int,
    val contentType: String? = null,
    val sample: String = "",
    val requestHeaders: Map<String, String> = emptyMap(),
) {
    val isSuccessful: Boolean
        get() = statusCode in 200..299

    /** 实际读到的采样字节数 */
    val byteCount: Int
        get() = sample.length
}
