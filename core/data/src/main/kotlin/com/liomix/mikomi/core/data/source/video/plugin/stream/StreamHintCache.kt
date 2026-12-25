package com.liomix.mikomi.core.data.source.video.plugin.stream

import com.liomix.mikomi.core.model.video.VideoStreamKind
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 会话内的正向 hint：记住「这条线路这一集」刚刚验证过的直链，下次出流先探它。
 *
 * 只存已验证的直链，不存失败 / 网页结论，不落盘；源被启停、修改或删除时按 sourceId 清掉。
 * key 带 episodeUrl，切集不会命中上一集的地址。
 */
@Singleton
class StreamHintCache @Inject constructor() {

    data class Hint(val url: String, val kind: VideoStreamKind)

    private data class Key(val sourceId: String, val lineName: String, val episodeUrl: String)

    private val entries = ConcurrentHashMap<Key, Hint>()

    fun get(sourceId: String, lineName: String, episodeUrl: String): Hint? =
        entries[Key(sourceId, lineName, episodeUrl)]

    fun put(
        sourceId: String,
        lineName: String,
        episodeUrl: String,
        url: String,
        kind: VideoStreamKind,
    ) {
        entries[Key(sourceId, lineName, episodeUrl)] = Hint(url, kind)
    }

    fun remove(sourceId: String, lineName: String, episodeUrl: String) {
        entries.remove(Key(sourceId, lineName, episodeUrl))
    }

    /** 清掉某个源下的全部 hint（源被启停 / 修改 / 删除时调） */
    fun invalidate(sourceId: String) {
        entries.keys.filter { it.sourceId == sourceId }.forEach(entries::remove)
    }
}
