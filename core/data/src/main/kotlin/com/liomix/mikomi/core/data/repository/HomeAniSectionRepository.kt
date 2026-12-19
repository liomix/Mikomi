package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.model.Anime
import kotlinx.coroutines.flow.Flow

/**
 * 首页动漫区的数据接口：页面只依赖这个抽象，不知道背后是 Bangumi、Room 还是别家。
 *
 * 本地库是单一事实源：页面订阅 [observeHomeAnime] 永远读本地缓存，
 * 网络取数走 [refreshHomeAnime] 成功后整批回写本地；
 * 失败或数据过期都保留已有缓存，不把页面清空。
 */
interface HomeAniSectionRepository {

    /** 订阅首页动漫区的动画列表（来自本地缓存，按展示顺序） */
    fun observeHomeAnime(): Flow<List<Anime>>

    /**
     * 缓存为空或超过有效期时拉取 Bangumi 并回写本地；[force] 为 true 时忽略 TTL 强制刷新。
     * 刷新失败时保持原缓存不变。
     */
    suspend fun refreshHomeAnime(force: Boolean = false): DataResult<Unit>
}
