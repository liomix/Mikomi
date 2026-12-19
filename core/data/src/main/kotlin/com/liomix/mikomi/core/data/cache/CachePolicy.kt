package com.liomix.mikomi.core.data.cache

/**
 * 各区域缓存的过期口径：只有这一处决定「多久算旧」，仓库不各写一套。
 */
internal object  CachePolicy {
    /** 首页动漫区：榜单变化慢，24 小时内直接用本地缓存即开即显 */
    const val HOME_ANIME_TTL_MS = 24 * 60 * 60 * 1000L

    /** 首页轮播：运营位按半天更新，12 小时内用本地缓存 */
    const val HOME_CAROUSEL_TTL_MS = 12 * 60 * 60 * 1000L

    /** 还没写过缓存，或距上次写入已达到/超过 TTL，就该联网刷新 */
    fun isStale(lastUpdatedAtEpochMs: Long?, nowEpochMs: Long, ttlMs: Long): Boolean =
        lastUpdatedAtEpochMs == null || nowEpochMs - lastUpdatedAtEpochMs >= ttlMs
}
