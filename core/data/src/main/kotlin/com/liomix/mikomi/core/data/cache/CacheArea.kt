package com.liomix.mikomi.core.data.cache

/**
 * 需要记录刷新时间的缓存分区：一个分区对应一份可独立刷新、独立过期的本地数据。
 *
 * 缓存标识与 TTL 放在同一枚举里：新增缓存只加一行，刷新时间存哪、多久算旧都由它自己说清，
 * 不会散落在各个仓库里各写一份常量。
 *
 * @param storageKey 刷新时间在 DataStore 里的键名后缀（只增不改，避免升级后旧时间读不到）
 * @param ttlMs 缓存有效期：距上次成功刷新超过它就算旧
 */
enum class CacheArea(
    val storageKey: String,
    val ttlMs: Long,
) {
    /** 首页动漫区：趋势榜 24 小时内直接用本地缓存即开即显 */
    HomeAnime("home_anime", 24 * 60 * 60 * 1000L),

    /** 首页轮播：运营位按半天更新，12 小时内用本地缓存 */
    HomeCarousel("home_carousel", 12 * 60 * 60 * 1000L),

    /** 搜索页热搜：同为运营位，12 小时内用本地缓存 */
    SearchHot("search_hot", 12 * 60 * 60 * 1000L),
}
