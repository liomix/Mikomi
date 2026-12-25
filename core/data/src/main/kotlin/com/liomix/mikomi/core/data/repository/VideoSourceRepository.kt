package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.model.video.SourceProbe
import com.liomix.mikomi.core.model.video.VideoLine
import com.liomix.mikomi.core.model.video.VideoSearchHit
import com.liomix.mikomi.core.model.video.VideoSource
import kotlinx.coroutines.flow.Flow

/**
 * 已安装视频源的唯一入口：列表 / 启停 / 排序 / 删除，以及源能力（搜索 / 选集 / 探测）。
 *
 * 页面只认这个接口，不接触规则原文、引擎或 ApiSource；具体执行交给对应 kind 的 Gateway。
 */
interface VideoSourceRepository {

    /** 订阅全部已安装源（顺序即优先级） */
    fun observeSources(): Flow<List<VideoSource>>

    /** 按源搜索；空列表表示源能跑但没搜到 */
    suspend fun search(sourceId: String, keyword: String): List<VideoSearchHit>

    /** 取一部片的线路；没有剧集时抛 VideoSourceException(NoEpisodes) */
    suspend fun episodes(sourceId: String, detailUrl: String): List<VideoLine>

    /**
     * 并发探测全部启用源（限流），结果顺序与已安装顺序一致。
     * 结果按归一化关键词做会话内缓存：详情抽屉探完，播放页直接复用；重试传 [forceRefresh] = true。
     */
    suspend fun probe(keyword: String, forceRefresh: Boolean = false): List<SourceProbe>

    /** 探测单个指定源 */
    suspend fun probe(sourceId: String, keyword: String): SourceProbe

    suspend fun setEnabled(sourceId: String, enabled: Boolean)

    suspend fun delete(sourceId: String)

    suspend fun reorder(sourceIds: List<String>)
}
