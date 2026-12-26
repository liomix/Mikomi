package com.liomix.mikomi.core.data.repository

import kotlinx.coroutines.flow.StateFlow

/**
 * 搜索历史仓储：跨页面、跨启动保存的最近检索词（去重置顶）。
 *
 * 搜索页与结果页各有自己的 ViewModel，历史不能跟着某个页面实例生灭：
 * 收口到这里共享一份持久状态，任何一页提交搜索都写进同一份历史，返回首页再进搜索页也还在。
 */
interface SearchHistoryRepository {
    /** 搜索历史，最近提交的在最前；热流，可直接读 [StateFlow.value] 当第一帧初值 */
    val history: StateFlow<List<String>>

    /** 记一次检索：去重后置顶；trim 后为空直接忽略 */
    suspend fun record(keyword: String)

    /** 删除单条历史 */
    suspend fun remove(keyword: String)

    /** 清空全部历史 */
    suspend fun clear()
}
