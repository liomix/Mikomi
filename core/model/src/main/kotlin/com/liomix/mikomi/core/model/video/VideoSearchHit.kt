package com.liomix.mikomi.core.model.video

/**
 * 某个视频源搜索到的一部片。
 *
 * @param title 站点给的片名，原样保留；是否就是目标番剧由上层匹配
 * @param url 详情页绝对地址
 */
data class VideoSearchHit(
    val title: String,
    val url: String,
)
