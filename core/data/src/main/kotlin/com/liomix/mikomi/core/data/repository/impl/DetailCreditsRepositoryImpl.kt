package com.liomix.mikomi.core.data.repository.impl

import com.liomix.mikomi.core.common.AppError
import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.ErrorKind
import com.liomix.mikomi.core.data.repository.DetailCreditsRepository
import com.liomix.mikomi.core.data.source.bangumi.BangumiSource
import com.liomix.mikomi.core.data.source.local.MikomiLocalSource
import com.liomix.mikomi.core.model.AnimeCredits
import com.liomix.mikomi.core.model.Comment
import com.liomix.mikomi.core.model.CreditDetail
import com.liomix.mikomi.core.model.CreditKind
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 详情主创仓库实现：本地 Room 缓存优先（OfflineFirst）。
 *
 * - 订阅路径只读 [MikomiLocalSource]，网络永远不直接喂页面；
 * - 刷新路径串行化：角色与制作人员并行取，各自成功就各自整段替换，失败的那一边保留旧缓存；
 * - 两边都失败才把错误交回页面；只要有一边成功就算这次刷新完成，避免一边接口抖动把整页拖进错误态。
 */
class DetailCreditsRepositoryImpl @Inject constructor(
    private val bangumiSource: BangumiSource,
    private val localSource: MikomiLocalSource,
) : DetailCreditsRepository {

    private val refreshMutex = Mutex()

    override fun observeCredits(animeId: String): Flow<AnimeCredits> =
        localSource.observeCredits(animeId)

    override suspend fun refreshCredits(animeId: String): DataResult<Unit> =
        refreshMutex.withLock {
            val subjectId = animeId.toIntOrNull()
                ?: return@withLock DataResult.Failure(
                    AppError(ErrorKind.NotFound, "无效的番剧 id：$animeId"),
                )
            val fetched = bangumiSource.getAnimeCredits(subjectId)
            var anySuccess = false
            var firstFailure: AppError? = null

            when (val characters = fetched.characters) {
                is DataResult.Success -> {
                    localSource.saveCredits(animeId, CreditKind.Character, characters.value)
                    anySuccess = true
                }
                is DataResult.Failure -> firstFailure = characters.error
            }
            when (val staff = fetched.staff) {
                is DataResult.Success -> {
                    localSource.saveCredits(animeId, CreditKind.Staff, staff.value)
                    anySuccess = true
                }
                is DataResult.Failure -> if (firstFailure == null) firstFailure = staff.error
            }

            if (anySuccess) {
                DataResult.Success(Unit)
            } else {
                DataResult.Failure(firstFailure ?: AppError(ErrorKind.Unknown, "加载失败"))
            }
        }

    override suspend fun getCreditDetail(creditId: String, kind: CreditKind): DataResult<CreditDetail> {
        val creatorId = creditId.toIntOrNull() ?: return invalidCreditId(creditId)
        return bangumiSource.getCreditDetail(creatorId, kind)
    }

    override suspend fun getCreditComments(
        creditId: String,
        kind: CreditKind,
    ): DataResult<List<Comment>> {
        val creatorId = creditId.toIntOrNull() ?: return invalidCreditId(creditId)
        return bangumiSource.getCreditComments(creatorId, kind)
    }

    private fun invalidCreditId(creditId: String): DataResult.Failure = DataResult.Failure(
        AppError(ErrorKind.NotFound, "无效的主创 id：$creditId"),
    )
}
