package com.liomix.mikomi.core.model.video

/**
 * WebView 嗅探到的一条原始候选，页面层只负责上报，不做判定。
 *
 * @param url 候选地址（绝对地址）
 * @param headers 触发这次请求的请求头（页面自报时为空）
 * @param cookie 上报时的会话 Cookie（页面自报时由 WebView 现取）
 * @param origin 候选从哪里来：网络层拦截，还是页面脚本自报；两者判定口径不同
 */
data class StreamCandidate(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val cookie: String? = null,
    val origin: CandidateOrigin,
)

/** 候选来源 */
enum class CandidateOrigin {
    /** WebView 网络层 `shouldInterceptRequest` 截到，可能带 Range、可能没有后缀 */
    Network,

    /** 页面脚本自报（`<video src>`、读到 `#EXTM3U` 正文等），没有后缀也没有 Range 也可能可信 */
    Page,
}
