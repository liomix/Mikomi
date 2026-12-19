package com.liomix.mikomi.core.data.cache

/**
 * 缓存过期规则：只有这一处判断「要不要联网刷新」，各仓库不再自己拼时间比较。
 *
 * 刷新时间统一由 [CacheTimestamps] 管理，TTL 跟着 [CacheArea] 走。
 */
internal object CachePolicy {

    /**
     * 是否需要刷新这个缓存分区：
     * - [force] 为 true 直接返回 true，不读本地刷新时间；
     * - 否则距上次成功刷新已达到/超过 TTL（或从未刷新过）才刷新。
     */
    suspend fun needsRefresh(
        timestamps: CacheTimestamps,
        key: CacheArea,
        force: Boolean,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (force) return true
        val lastRefreshedAt = timestamps.refreshedAt(key)
        return lastRefreshedAt == null || nowEpochMs - lastRefreshedAt >= key.ttlMs
    }
}
