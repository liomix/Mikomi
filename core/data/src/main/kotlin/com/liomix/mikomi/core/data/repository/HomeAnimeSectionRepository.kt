package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.model.Anime
import kotlinx.coroutines.flow.Flow

/**
 * 首页动漫区当前对外展示的快照：本地已加载的全部条目及是否到末页。
 *
 * @param items 已按趋势榜顺序排好的条目（来自本地缓存）
 * @param endReached 数据源已经到末页，界面不再触发加载更多
 */
data class HomeAnimeFeed(
    val items: List<Anime> = emptyList(),
    val endReached: Boolean = false,
)

/**
 * 首页动漫区的数据接口：页面只依赖这个抽象，不知道背后是 Bangumi、Room 还是别家。
 *
 * 本地库是单一事实源：页面订阅 [observeHomeAnime] 永远读本地缓存，
 * 网络取数分成两条路径：
 * - [refreshHomeAnime]：首屏/下拉刷新，重置游标重新取第一页并整批替换；
 * - [loadMoreHomeAnime]：增量分页，把下一页按服务端顺序追加到已有缓存后面。
 *
 * 任意一条失败都保留已有缓存，不把页面清空。
 */
interface HomeAnimeSectionRepository {

    /** 订阅首页动漫区列表与末页状态（来自本地缓存，顺序与趋势榜一致） */
    fun observeHomeAnime(): Flow<HomeAnimeFeed>

    /**
     * 取第一页并重置本地缓存与分页游标；[force] 为 true 时忽略 TTL 强制联网。
     * 刷新失败时保持原缓存不变。
     */
    suspend fun refreshHomeAnime(force: Boolean = false): DataResult<Unit>

    /**
     * 加载下一页并与缓存合并；已到末页、缓存为空（首屏还没来）或已有请求在跑时直接成功返回。
     * 失败保持原缓存与游标不变，由界面下次触底再试。
     */
    suspend fun loadMoreHomeAnime(): DataResult<Unit>
}
