package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.model.SearchHot
import kotlinx.coroutines.flow.Flow

/**
 * 搜索页「Mikomi热搜」的数据接口：只走 Mikomi-Res 静态资源（`search-hot/search_hot.json`），
 * 与 Bangumi 无关。
 *
 * 本地库是单一事实源：订阅读缓存（已按 sort 排好），刷新成功后整批回写本地。
 */
interface SearchHotRepository {

    /** 订阅热搜条目（来自本地缓存，已按展示顺序排好，含两个分类） */
    fun observeSearchHot(): Flow<List<SearchHot>>

    /**
     * 缓存为空或超过有效期时拉取 Mikomi 静态 JSON 并回写本地；[force] 为 true 时忽略 TTL 强制刷新。
     * 刷新失败时保持原缓存不变。
     */
    suspend fun refreshSearchHot(force: Boolean = false): DataResult<Unit>
}
