package com.liomix.mikomi.core.data.repository.impl

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.data.repository.SearchAnimePage
import com.liomix.mikomi.core.data.repository.SearchRepository
import com.liomix.mikomi.core.data.source.bangumi.BangumiSource
import com.liomix.mikomi.core.data.source.bangumi.SearchMatch
import javax.inject.Inject

/** 整页都被标题过滤滤空时最多连续往后跳几页，避免异常数据下无限翻页 */
private const val MaxSkippedPages = 3

/**
 * 搜索仓库实现：建议与结果都走 Bangumi 数据源，不落 Room。
 *
 * 关键词在这里统一 trim：全空白时建议给空列表、结果给空页，不白跑一次网络；
 * 结果把数据源的页面模型转换成仓库层的 [SearchAnimePage]，上层不接触 Bangumi 的类型。
 *
 * 两个出口都只保留标题（展示名或原名）与关键词相像的条目（规则见 [SearchMatch]）：
 * 服务端按匹配度返回，命中可能来自别名 / 简介 / 标签，不滤的话结果里会混进标题完全不相干的条目。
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
        // 建议的标题过滤在数据源按 DTO 的中文名 / 原名做（这里只拿得到展示标题，日文原名会被误滤）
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
        // 整页过滤后为空、而服务端后面还有页：继续往后翻（最多连跳 [MaxSkippedPages] 页）。
        // 否则这一页没有任何可见新增，网格不会重新触底预取，后面真正的命中就被埋住了。
        var cursor = offset
        var skipped = 0
        while (true) {
            when (val result = bangumiSource.searchAnime(trimmed, cursor, limit)) {
                is DataResult.Failure -> return result
                is DataResult.Success -> {
                    val page = result.value
                    val matched = page.items.filter { item ->
                        SearchMatch.matches(trimmed, item.title, item.originalTitle)
                    }
                    if (matched.isNotEmpty() || page.endReached || skipped >= MaxSkippedPages) {
                        return DataResult.Success(
                            SearchAnimePage(
                                items = matched,
                                total = page.total,
                                nextOffset = page.nextOffset,
                                endReached = page.endReached,
                            ),
                        )
                    }
                    cursor = page.nextOffset
                    skipped++
                }
            }
        }
    }
}
