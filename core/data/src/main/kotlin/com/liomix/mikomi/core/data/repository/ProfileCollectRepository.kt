package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.model.Anime
import kotlinx.coroutines.flow.Flow

/**
 * 收藏仓库：收藏列表与收藏状态读写的唯一入口（详情页收藏按钮、个人页收藏区共用）。
 *
 * 单一事实源是本地 Room 的 `anime` 行（`isCollected` 标记 + `collectedAtEpochMs` 收藏时间）：
 * 订阅流按最近收藏在前发射；收藏 / 取消只改标记与时间，不删除番剧缓存行，详情页仍能离线回看。
 */
interface ProfileCollectRepository {

    /** 全部已收藏番剧，最近收藏的在前；空表时发射空列表 */
    val collections: Flow<List<Anime>>

    /**
     * 收藏 / 取消收藏。
     *
     * 本地已有这一行时只改标记与收藏时间（保留首页推荐位等其它状态）；
     * 还没有这一行时用传入的 [anime] 建行，保证由预览直接进详情也能收藏。
     */
    suspend fun setCollected(anime: Anime, collected: Boolean)

    /** 批量取消收藏（空集合忽略） */
    suspend fun remove(animeIds: Collection<String>)
}
