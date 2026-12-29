package com.liomix.mikomi.core.data.repository.impl

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.map
import com.liomix.mikomi.core.data.cache.CacheArea
import com.liomix.mikomi.core.data.cache.CachePolicy
import com.liomix.mikomi.core.data.cache.CacheTimestamps
import com.liomix.mikomi.core.data.repository.HomeCarouselRepository
import com.liomix.mikomi.core.data.source.local.MikomiLocalSource
import com.liomix.mikomi.core.data.source.mikomi.MikomiSource
import com.liomix.mikomi.core.model.Carousel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 首页轮播仓库实现：本地缓存优先（OfflineFirst）。
 *
 * 数据的唯一远程来源是 [MikomiSource]（自家的 GitHub Pages 静态 JSON），不回退 Bangumi；
 * - 订阅路径永远读 [MikomiLocalSource]（Room）；
 * - 刷新路径按 [CacheArea.HomeCarousel] 的 TTL 判断是否需要联网，
 *   成功前先过滤半截条目、按 sort 排序并去重，再整批回写本地并记录刷新时间；
 * - 失败时保持已有缓存；并发刷新用锁串行化并二次检查 TTL。
 */
class HomeCarouselRepositoryImpl @Inject constructor(
    private val mikomiSource: MikomiSource,
    private val localSource: MikomiLocalSource,
    private val cacheTimestamps: CacheTimestamps,
) : HomeCarouselRepository {

    private val refreshMutex = Mutex()

    override fun observeHomeCarousel(): Flow<List<Carousel>> = localSource.observeCarousel()

    override suspend fun refreshHomeCarousel(force: Boolean): DataResult<Unit> =
        refreshMutex.withLock {
            if (!CachePolicy.needsRefresh(cacheTimestamps, CacheArea.HomeCarousel, force)) {
                return@withLock DataResult.Success(Unit)
            }

            mikomiSource.getHomeCarousels().map { list ->
                val cleaned = list
                    .filter { it.id.isNotBlank() && it.animeId.isNotBlank() && it.bannerUrl.isNotBlank() }
                    // 排序权重小的在前，同权按 id 稳定兜底
                    .sortedWith(compareBy<Carousel>({ it.sort }, { it.id }))
                    .distinctBy { it.id }
                // 内容没变就不重写：避免一次多余的 Room 失效与整页重组
                if (localSource.homeCarouselSnapshot() != cleaned) {
                    localSource.replaceCarousel(cleaned)
                }
                cacheTimestamps.markRefreshed(CacheArea.HomeCarousel)
            }
        }
}
