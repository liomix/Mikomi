package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.model.WatchHistory
import kotlinx.coroutines.flow.Flow

/**
 * 观看历史仓库：个人页「历史」标签的唯一数据入口，也供播放页回写进度。
 *
 * 单一事实源是本地 Room（`watch_history` 表）：一部番剧只留最近观看的那一集，
 * 订阅流永远按最近观看时间倒序；不联网，不缓存远程数据。
 */
interface ProfileWatchHistoryRepository {

    /** 全部观看记录，最近观看的在前；空表时发射空列表 */
    val history: Flow<List<WatchHistory>>

    /** 写入 / 覆盖一条观看记录（按 [WatchHistory.animeId] 主键覆盖） */
    suspend fun record(entry: WatchHistory)

    /** 批量删除观看记录（空集合忽略） */
    suspend fun remove(animeIds: Collection<String>)

    /** 清空全部观看记录 */
    suspend fun clear()
}
