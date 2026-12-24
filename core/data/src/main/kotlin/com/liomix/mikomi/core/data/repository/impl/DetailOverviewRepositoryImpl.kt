package com.liomix.mikomi.core.data.repository.impl

import com.liomix.mikomi.core.common.AppError
import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.ErrorKind
import com.liomix.mikomi.core.common.map
import com.liomix.mikomi.core.data.repository.DetailOverviewRepository
import com.liomix.mikomi.core.data.source.bangumi.BangumiSource
import com.liomix.mikomi.core.data.source.local.MikomiLocalSource
import com.liomix.mikomi.core.model.Anime
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 详情页动漫基础数据仓库实现：本地 Room 缓存优先（OfflineFirst）。
 *
 * - 订阅路径只读 [MikomiLocalSource]，网络永远不直接喂页面；
 * - 刷新路径串行化，取 Bangumi 条目详情映射成 [Anime]（首播/排名/评分、简介/标签一起落库）；
 * - 收藏只改本地标记，与刷新共用同一条记录，不单独走网络；
 * - 同一部番剧重复打开时先在页面显示旧缓存，网络回来只更新有变化的字段；
 *   失败保留旧缓存，不把详情页清空成错误页。
 */
class DetailOverviewRepositoryImpl @Inject constructor(
    private val bangumiSource: BangumiSource,
    private val localSource: MikomiLocalSource,
) : DetailOverviewRepository {

    private val refreshMutex = Mutex()

    override fun observeAnime(animeId: String): Flow<Anime?> =
        localSource.observeAnime(animeId)

    override suspend fun refreshAnime(animeId: String): DataResult<Unit> =
        refreshMutex.withLock {
            val subjectId = animeId.toIntOrNull()
                ?: return@withLock DataResult.Failure(
                    AppError(ErrorKind.NotFound, "无效的番剧 id：$animeId"),
                )
            bangumiSource.getAnimeDetail(subjectId).map { anime ->
                // 以路由 id 为缓存行主键，避免接口返回 id 与路由格式差异导致订阅不到
                localSource.saveAnime(anime.copy(id = animeId))
            }
        }

    override suspend fun setFavorite(anime: Anime, favorite: Boolean) {
        localSource.setFavorite(anime, favorite)
    }
}
