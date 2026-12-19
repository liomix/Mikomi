package com.liomix.mikomi.core.data.cache

/**
 * 各区域缓存的过期口径：只有这一处决定「多久算旧」，仓库不各写一套。
 */
internal object CachePolicy {
    /** 首页动漫区：榜单不常变，10 分钟内直接用本地缓存即开即显 */
    const val HOME_ANIME_TTL_MS = 10 * 60 * 1000L

    /** 首页轮播：运营位可能随时调整，5 分钟刷新一次 */
    const val HOME_CAROUSEL_TTL_MS = 5 * 60 * 1000L

    /** 还没写过缓存，或距上次写入已达到/超过 TTL，就该联网刷新 */
    fun isStale(lastUpdatedAtEpochMs: Long?, nowEpochMs: Long, ttlMs: Long): Boolean =
        lastUpdatedAtEpochMs == null || nowEpochMs - lastUpdatedAtEpochMs >= ttlMs
}
