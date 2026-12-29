package com.liomix.mikomi.core.data.repository.impl

import com.liomix.mikomi.core.common.AppError
import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.ErrorKind
import com.liomix.mikomi.core.common.map
import com.liomix.mikomi.core.data.repository.VideoEpisodeTitleRepository
import com.liomix.mikomi.core.data.source.bangumi.BangumiSource
import com.liomix.mikomi.core.data.source.local.MikomiLocalSource
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 剧集小标题仓库实现：本地 Room 缓存优先（OfflineFirst）。
 *
 * - 订阅路径只读 [MikomiLocalSource]，网络永远不直接喂页面；
 * - 刷新路径串行化：拉 Bangumi 本篇章节后整段替换本地缓存（内容一致不写库）；
 * - 标题是静态元数据，刷新失败保留旧缓存，播放不受影响。
 */
class VideoEpisodeTitleRepositoryImpl @Inject constructor(
    private val bangumiSource: BangumiSource,
    private val localSource: MikomiLocalSource,
) : VideoEpisodeTitleRepository {

    private val refreshMutex = Mutex()

    override fun observeTitles(animeId: String): Flow<Map<Int, String>> =
        localSource.observeEpisodeTitles(animeId).map { titles ->
            titles.associate { it.number to it.title }
        }

    override suspend fun refreshTitles(animeId: String): DataResult<Unit> =
        refreshMutex.withLock {
            val subjectId = animeId.toIntOrNull()
                ?: return@withLock DataResult.Failure(
                    AppError(ErrorKind.NotFound, "无效的番剧 id：$animeId"),
                )
            bangumiSource.getAnimeEpisodeTitles(subjectId).map { titles ->
                localSource.replaceEpisodeTitles(animeId, titles)
            }
        }
}
