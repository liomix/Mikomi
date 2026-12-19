package com.liomix.mikomi.core.data.repository.impl

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.map
import com.liomix.mikomi.core.data.cache.CachePolicy
import com.liomix.mikomi.core.data.repository.HomeAniFeed
import com.liomix.mikomi.core.data.repository.HomeAniSectionRepository
import com.liomix.mikomi.core.data.source.bangumi.BangumiSource
import com.liomix.mikomi.core.data.source.local.MikomiLocalSource
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 首页动漫区仓库实现：本地缓存优先（OfflineFirst）+ 增量分页。
 *
 * - 订阅路径：条目表与分页游标都来自 [MikomiLocalSource]（Room），两者合成一个快照；
 * - 刷新路径：按 [CachePolicy.HOME_ANIME_TTL_MS] 判断是否联网，成功取第一页后整批替换并重置游标；
 * - 加载更多路径：读本地游标取下一页，按 id 去重后**追加**到已有列表末尾，
 *   顺序直接沿用趋势榜返回顺序；游标推进但保留原来的缓存时间（TTL 只由首屏刷新重置）；
 * - 刷新与加载更多共用同一把锁串行化，进入锁后二次检查状态，避免重复请求与交叉写入。
 */
class HomeAniSectionRepositoryImpl @Inject constructor(
    private val bangumiSource: BangumiSource,
    private val localSource: MikomiLocalSource,
) : HomeAniSectionRepository {

    private val refreshMutex = Mutex()

    override fun observeHomeAnime(): Flow<HomeAniFeed> = combine(
        localSource.observeHomeAniSection(),
        localSource.observeHomeAniSectionEndReached(),
    ) { items, endReached ->
        HomeAniFeed(items = items, endReached = endReached)
    }

    override suspend fun refreshHomeAnime(force: Boolean): DataResult<Unit> =
        refreshMutex.withLock {
            val now = System.currentTimeMillis()
            val stale = CachePolicy.isStale(
                lastUpdatedAtEpochMs = localSource.homeAniSectionLastUpdatedAt(),
                nowEpochMs = now,
                ttlMs = CachePolicy.HOME_ANIME_TTL_MS,
            )
            if (!force && !stale) return@withLock DataResult.Success(Unit)

            bangumiSource.getHomeAnime(offset = 0).map { page ->
                localSource.replaceHomeAniSection(
                    items = page.items.distinctBy { it.id },
                    updatedAtEpochMs = System.currentTimeMillis(),
                    nextOffset = page.nextOffset,
                    endReached = page.endReached,
                )
            }
        }

    override suspend fun loadMoreHomeAnime(): DataResult<Unit> =
        refreshMutex.withLock {
            if (localSource.homeAniSectionEndReached()) return@withLock DataResult.Success(Unit)

            val cached = localSource.homeAniSectionSnapshot()
            // 首屏还没拉到时不做分页：交给 refresh 拉第一页并建立游标
            if (cached.isEmpty()) return@withLock DataResult.Success(Unit)

            val offset = localSource.homeAniSectionNextOffset()
            bangumiSource.getHomeAnime(offset = offset).map { page ->
                // 趋势榜翻页期间条目会升降位，按 id 去重、先到先留，保持服务端顺序
                val merged = (cached + page.items).distinctBy { it.id }
                // 加载更多不重置首屏的 TTL：只有真正重新拉第一页才刷新缓存时间
                val refreshedAt = localSource.homeAniSectionLastUpdatedAt() ?: System.currentTimeMillis()
                localSource.replaceHomeAniSection(
                    items = merged,
                    updatedAtEpochMs = refreshedAt,
                    nextOffset = page.nextOffset,
                    endReached = page.endReached,
                )
            }
        }
}
