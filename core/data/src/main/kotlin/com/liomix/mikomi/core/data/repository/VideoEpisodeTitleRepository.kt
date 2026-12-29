package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.common.DataResult
import kotlinx.coroutines.flow.Flow

/**
 * 番剧剧集小标题仓库：播放页选集与观看历史用的小标题统一从这里来。
 *
 * 播放源的剧集名经常只是纯数字（「1」「2」…），不可用作副标题；
 * 真正的小标题来自 Bangumi 本篇章节，按集号索引。
 * 本地 Room 是单一事实源：页面只订阅 [observeTitles]，网络结果由 [refreshTitles] 回写，
 * 刷新失败保留旧缓存、不阻断播放。
 */
interface VideoEpisodeTitleRepository {

    /** 订阅某部番剧各集小标题（集号 → 小标题）；本地暂无缓存时发空表 */
    fun observeTitles(animeId: String): Flow<Map<Int, String>>

    /**
     * 拉 Bangumi 本篇章节并回写本地；[animeId] 是领域 id（Bangumi 数字 id 字符串）。
     * 失败时保持原缓存不变，调用方按非关键数据静默忽略即可。
     */
    suspend fun refreshTitles(animeId: String): DataResult<Unit>
}
