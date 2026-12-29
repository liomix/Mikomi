package com.liomix.mikomi.core.data.repository.impl

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.map
import com.liomix.mikomi.core.data.cache.CacheArea
import com.liomix.mikomi.core.data.cache.CachePolicy
import com.liomix.mikomi.core.data.cache.CacheTimestamps
import com.liomix.mikomi.core.data.repository.HomeAnimeFeed
import com.liomix.mikomi.core.data.repository.HomeAnimeSectionRepository
import com.liomix.mikomi.core.data.source.bangumi.BangumiSource
import com.liomix.mikomi.core.data.source.local.MikomiLocalSource
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 首页动漫区仓库实现：本地缓存优先（OfflineFirst）+ 增量分页。
 *
 * - 订阅路径：[MikomiLocalSource] 用同一条查询返回条目与末页状态，这里只转成对外快照；
 * - 刷新路径：按 [CacheArea.HomeAnime] 的 TTL 判断是否联网，成功取第一页后整批替换并重置游标，
 *   写成功后由 [CacheTimestamps] 记下刷新时间；
 * - 加载更多路径：读本地游标取下一页，按 id 去重后只把**新增条目**追加进库（不重写已有行），
 *   顺序直接沿用趋势榜返回顺序；不改刷新时间（TTL 只由首屏刷新重置）；
 * - 刷新与加载更多共用同一把锁串行化，进入锁后二次检查状态，避免重复请求与交叉写入。
 */
class HomeAnimeSectionRepositoryImpl @Inject constructor(
    private val bangumiSource: BangumiSource,
    private val localSource: MikomiLocalSource,
    private val cacheTimestamps: CacheTimestamps,
) : HomeAnimeSectionRepository {

    private val refreshMutex = Mutex()

    override fun observeHomeAnime(): Flow<HomeAnimeFeed> =
        localSource.observeHomeAnimeSection().map { snapshot ->
            HomeAnimeFeed(items = snapshot.items, endReached = snapshot.endReached)
        }

    override suspend fun refreshHomeAnime(force: Boolean): DataResult<Unit> =
        refreshMutex.withLock {
            if (!CachePolicy.needsRefresh(cacheTimestamps, CacheArea.HomeAnime, force)) {
                return@withLock DataResult.Success(Unit)
            }

            bangumiSource.getHomeAnime(offset = 0).map { page ->
                val items = page.items.distinctBy { it.id }
                // 内容没变就不重写数据库：Room 不会白白再发一轮，页面也就不重组一次
                val unchanged = localSource.homeAnimeSectionSnapshot() == items &&
                    localSource.homeAnimeSectionNextOffset() == page.nextOffset &&
                    localSource.homeAnimeSectionEndReached() == page.endReached
                if (!unchanged) {
                    localSource.replaceHomeAnimeSection(
                        items = items,
                        nextOffset = page.nextOffset,
                        endReached = page.endReached,
                    )
                }
                cacheTimestamps.markRefreshed(CacheArea.HomeAnime)
            }
        }

    override suspend fun loadMoreHomeAnime(): DataResult<Unit> =
        refreshMutex.withLock {
            if (localSource.homeAnimeSectionEndReached()) return@withLock DataResult.Success(Unit)

            val cached = localSource.homeAnimeSectionSnapshot()
            // 首屏还没拉到时不做分页：交给 refresh 拉第一页并建立游标
            if (cached.isEmpty()) return@withLock DataResult.Success(Unit)

            val offset = localSource.homeAnimeSectionNextOffset()
            bangumiSource.getHomeAnime(offset = offset).map { page ->
                // 趋势榜翻页期间条目会升降位，按 id 去重、先到先留，保持服务端顺序
                val seenIds = cached.mapTo(HashSet()) { it.id }
                val appended = page.items.filter { seenIds.add(it.id) }
                // 只追加新条目并推进游标；刷新时间只在首屏刷新时记录，翻页不延长 TTL
                localSource.appendHomeAnimeSection(
                    newItems = appended,
                    nextOffset = page.nextOffset,
                    endReached = page.endReached,
                )
            }
        }
}
