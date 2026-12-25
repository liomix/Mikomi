package com.liomix.mikomi.core.model.video

/**
 * 一条线路及其剧集。
 *
 * 线路是站点的概念：同一部番常有多条线路，清晰度与可用性各不相同，出流方式也可能完全不一样。
 * [name] 由我们按出现顺序编号（`线路1`、`线路2`…），不取站点文本
 * （站点那边通常是整个容器的拼接文本，既不像名字也会随集数变化）。
 */
data class VideoLine(
    val name: String,
    val episodes: List<VideoEpisode>,
)
