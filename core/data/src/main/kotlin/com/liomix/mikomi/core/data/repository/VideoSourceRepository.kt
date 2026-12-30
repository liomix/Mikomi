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
     * 渐进式探测全部启用源：每完成一个源就发射一次「当前已就绪的结果」，
     * 结果始终按已安装顺序排列，全部完成后流结束。首屏不必等最慢的源。
     *
     * 结果按归一化关键词分源缓存：再次打开只探测尚未命中的源；取消收集中断后已完成的源也会留在缓存里。
     * 重试传 [forceRefresh] = true 清空该关键词的缓存。
     */
    fun probeProgress(keyword: String, forceRefresh: Boolean = false): Flow<List<SourceProbe>>

    /**
     * 并发探测全部启用源（限流），等全部完成后一次性返回；结果顺序与已安装顺序一致。
     * 与 [probeProgress] 共用同一份分源缓存：详情抽屉探完，播放页直接复用；重试传 [forceRefresh] = true。
     */
    suspend fun probe(keyword: String, forceRefresh: Boolean = false): List<SourceProbe>

    /** 探测单个指定源 */
    suspend fun probe(sourceId: String, keyword: String): SourceProbe

    suspend fun setEnabled(sourceId: String, enabled: Boolean)

    suspend fun delete(sourceId: String)

    suspend fun reorder(sourceIds: List<String>)
}
