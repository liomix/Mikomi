package com.liomix.mikomi.core.data.source.video.plugin.rule

import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 已解析规则的会话外内存缓存：sourceId → VideoRuleDocument。
 *
 * 出流与搜索都不该每次重读规则 JSON；源被启停 / 修改 / 删除时由仓库调用 [invalidate]。
 */
@Singleton
class VideoRuleCache @Inject constructor() {

    private val documents = ConcurrentHashMap<String, VideoRuleDocument>()

    fun get(sourceId: String): VideoRuleDocument? = documents[sourceId]

    fun put(sourceId: String, document: VideoRuleDocument) {
        documents[sourceId] = document
    }

    fun invalidate(sourceId: String) {
        documents.remove(sourceId)
    }
}
