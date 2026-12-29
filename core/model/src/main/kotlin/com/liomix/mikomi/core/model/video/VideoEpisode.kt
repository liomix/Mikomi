package com.liomix.mikomi.core.model.video

/**
 * 站点上的一集。
 *
 * 集号不从 [title] 里猜：站点写法五花八门（「第01集」「EP01」「01」），
 * 顺序以所在线路的列表顺序为准，展示用原文。
 *
 * @param title 站点给的集名原文
 * @param url 这一集的播放页绝对地址
 */
data class VideoEpisode(
    val title: String,
    val url: String,
)
