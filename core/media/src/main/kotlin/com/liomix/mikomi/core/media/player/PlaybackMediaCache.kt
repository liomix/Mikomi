package com.liomix.mikomi.core.media.player

import android.content.Context
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.database.StandaloneDatabaseProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 当前播放会话的媒体缓存：把已播过的数据留在本地，往回拖进度条时直接命中缓存秒回。
 *
 * 设计取舍：
 * - 只缓存实际播放过的内容，LRU 上限兜底磁盘占用；刚读过的播放点附近访问时间最新，天然优先保留；
 * - 缓存键 = 媒体标识 + 去掉查询串的 URL：同一集重新出流换了签名参数，路径不变仍能命中；
 *   不同线路 / 换源用不同媒体标识隔离，不会把别的线路的数据误当本集；
 * - 缓存初始化失败或读写异常时透明降级回上游网络（[CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR]），不阻断播放。
 */
@Singleton
class PlaybackMediaCache @Inject constructor(
    @ApplicationContext context: Context,
) {

    private val cache: SimpleCache? = runCatching {
        SimpleCache(
            File(context.cacheDir, CACHE_DIR),
            LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
            StandaloneDatabaseProvider(context),
        )
    }.getOrNull()

    /** 给上游数据源套上缓存；[mediaKey] 为空或缓存不可用时原样返回上游 */
    fun wrap(upstream: DataSource.Factory, mediaKey: String?): DataSource.Factory {
        val cache = cache ?: return upstream
        if (mediaKey.isNullOrBlank()) return upstream
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setCacheKeyFactory { dataSpec ->
                val normalized = dataSpec.uri.buildUpon().clearQuery().fragment(null).build()
                "$mediaKey|$normalized"
            }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    private companion object {
        const val CACHE_DIR = "playback_media_cache"

        /** 缓存上限：约几集常见清晰度的已播数据，超出按最近最少使用淘汰 */
        const val MAX_CACHE_BYTES = 256L * 1024 * 1024
    }
}
