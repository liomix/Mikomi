package com.liomix.mikomi.core.data.repository.impl

import com.liomix.mikomi.core.common.AppError
import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.ErrorKind
import com.liomix.mikomi.core.common.map
import com.liomix.mikomi.core.data.repository.CommentPage
import com.liomix.mikomi.core.data.repository.DetailCommentRepository
import com.liomix.mikomi.core.data.source.bangumi.BangumiSource
import javax.inject.Inject

/**
 * 详情页动漫评论仓库实现：按页直取远端，不做本地缓存。
 *
 * 评论随时会增删、总量可能上千，缓存全量既占空间又难保证新鲜；
 * 翻页游标与已加载页由 ViewModel 持有，失败时保持已加载内容并在底部重试。
 */
class DetailCommentRepositoryImpl @Inject constructor(
    private val bangumiSource: BangumiSource,
) : DetailCommentRepository {

    override suspend fun getComments(
        animeId: String,
        offset: Int,
        limit: Int,
    ): DataResult<CommentPage> {
        val subjectId = animeId.toIntOrNull()
            ?: return DataResult.Failure(
                AppError(ErrorKind.NotFound, "无效的番剧 id：$animeId"),
            )
        return bangumiSource.getAnimeComments(subjectId, offset, limit).map { page ->
            CommentPage(
                comments = page.comments,
                nextOffset = page.nextOffset,
                endReached = page.endReached,
            )
        }
    }
}
