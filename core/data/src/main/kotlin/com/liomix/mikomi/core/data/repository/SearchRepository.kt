package com.liomix.mikomi.core.data.repository

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.model.Anime

/** 搜索的固定规格：建议与结果各一档 */
object SearchDefaults {
    /** 搜索建议条数：输入时的候选，一屏够看 */
    const val SuggestionLimit = 8

    /** 搜索结果单页条数：手机 3 列正好整行 */
    const val PageSize = 30
}

/**
 * 一页动漫搜索结果。
 *
 * @param items 本页映射后的领域条目，顺序沿用服务端匹配度
 * @param total 命中总数（结果页「共 X 部」）
 * @param nextOffset 下一页请求用的偏移量
 * @param endReached 本页不足一页或已到总数，没有下一页
 */
data class SearchAnimePage(
    val items: List<Anime>,
    val total: Int,
    val nextOffset: Int,
    val endReached: Boolean,
)

/**
 * 搜索仓库：对外提供「输入建议」与「分页搜索结果」，背后统一走 Bangumi 数据源。
 *
 * 建议是轻量的补全词（中文标题优先、去重）；结果是分页动漫条目。
 * 两者都是时效性内容，不写 Room 缓存，翻页游标与已加载页由结果页 ViewModel 持有；
 * 失败由调用方决定是清空建议还是就地重试。
 */
interface SearchRepository {

    /** 搜索建议：给已 trim 的关键词，返回少量标题候选；空关键词直接给空列表 */
    suspend fun getSuggestions(
        keyword: String,
        limit: Int = SearchDefaults.SuggestionLimit,
    ): DataResult<List<String>>

    /** 分页搜索动漫；[offset] 从 0 开始按 [SearchAnimePage.nextOffset] 推进 */
    suspend fun searchAnime(
        keyword: String,
        offset: Int = 0,
        limit: Int = SearchDefaults.PageSize,
    ): DataResult<SearchAnimePage>
}
