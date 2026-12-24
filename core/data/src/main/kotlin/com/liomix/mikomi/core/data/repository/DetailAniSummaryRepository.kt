package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.model.Anime
import kotlinx.coroutines.flow.Flow

/**
 * 详情页头部摘要的数据接口：按番剧 id 给出标题、封面、首播、排名、评分这一小块。
 *
 * 本地库是单一事实源：页面只订阅 [observeSummary]，网络结果由 [refreshSummary] 回写 Room；
 * 已有缓存时先显示旧值，刷新成功再更新，失败保留缓存不清空。
 */
interface DetailAniSummaryRepository {

    /** 订阅某部番剧的摘要；本地还没有缓存时先发 null */
    fun observeSummary(animeId: String): Flow<Anime?>

    /**
     * 拉远程摘要并回写本地；[animeId] 是领域 id（当前为 Bangumi 数字 id 字符串）。
     * 失败时保持原缓存不变，错误翻成 [DataResult.Failure] 交给页面决定是否提示。
     */
    suspend fun refreshSummary(animeId: String): DataResult<Unit>
}
