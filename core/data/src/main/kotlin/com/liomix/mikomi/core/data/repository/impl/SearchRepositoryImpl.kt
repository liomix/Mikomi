package com.liomix.mikomi.core.data.repository.impl

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.map
import com.liomix.mikomi.core.data.repository.SearchAnimePage
import com.liomix.mikomi.core.data.repository.SearchDefaults
import com.liomix.mikomi.core.data.repository.SearchRepository
import com.liomix.mikomi.core.data.source.bangumi.BangumiSource
import javax.inject.Inject

/**
 * 搜索仓库实现：建议与结果都走 Bangumi 数据源，不落 Room。
 *
 * 关键词在这里统一 trim：全空白时建议给空列表、结果给空页，不白跑一次网络；
 * 结果把数据源的页面模型转换成仓库层的 [SearchAnimePage]，上层不接触 Bangumi 的类型。
 */
class SearchRepositoryImpl @Inject constructor(
    private val bangumiSource: BangumiSource,
) : SearchRepository {

    override suspend fun getSuggestions(
        keyword: String,
        limit: Int,
    ): DataResult<List<String>> {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return DataResult.Success(emptyList())
        return bangumiSource.getSearchSuggestions(trimmed, limit)
    }

    override suspend fun searchAnime(
        keyword: String,
        offset: Int,
        limit: Int,
    ): DataResult<SearchAnimePage> {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) {
            return DataResult.Success(
                SearchAnimePage(
                    items = emptyList(),
                    total = 0,
                    nextOffset = offset,
                    endReached = true,
                ),
            )
        }
        return bangumiSource.searchAnime(trimmed, offset, limit).map { page ->
            SearchAnimePage(
                items = page.items,
                total = page.total,
                nextOffset = page.nextOffset,
                endReached = page.endReached,
            )
        }
    }
}
