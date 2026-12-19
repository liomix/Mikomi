package com.liomix.mikomi.core.data.repository.impl

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.map
import com.liomix.mikomi.core.data.cache.CachePolicy
import com.liomix.mikomi.core.data.repository.HomeAniSectionRepository
import com.liomix.mikomi.core.data.source.bangumi.BangumiSource
import com.liomix.mikomi.core.data.source.local.MikomiLocalSource
import com.liomix.mikomi.core.model.Anime
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 首页动漫区仓库实现：本地缓存优先（OfflineFirst）。
 *
 * - 订阅路径永远读 [MikomiLocalSource]（Room）；
 * - 刷新路径按 [CachePolicy.HOME_ANIME_TTL_MS] 判断是否需要联网，成功后整批回写本地；
 * - 并发刷新用同一把锁串行化，第二路进来会重新检查 TTL，避免重复请求与交叉写入。
 */
class HomeAniSectionRepositoryImpl @Inject constructor(
    private val bangumiSource: BangumiSource,
    private val localSource: MikomiLocalSource,
) : HomeAniSectionRepository {

    private val refreshMutex = Mutex()

    override fun observeHomeAnime(): Flow<List<Anime>> = localSource.observeHomeAniSection()

    override suspend fun refreshHomeAnime(force: Boolean): DataResult<Unit> =
        refreshMutex.withLock {
            val now = System.currentTimeMillis()
            val stale = CachePolicy.isStale(
                lastUpdatedAtEpochMs = localSource.homeAniSectionLastUpdatedAt(),
                nowEpochMs = now,
                ttlMs = CachePolicy.HOME_ANIME_TTL_MS,
            )
            if (!force && !stale) return@withLock DataResult.Success(Unit)

            bangumiSource.getHomeAnime().map { list ->
                localSource.replaceHomeAniSection(list, System.currentTimeMillis())
            }
        }
}
