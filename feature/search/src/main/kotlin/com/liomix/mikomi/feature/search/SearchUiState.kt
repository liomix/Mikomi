package com.liomix.mikomi.feature.search

import com.liomix.mikomi.core.model.Anime

/** 搜索页状态：检索词、输入建议、结果集与搜索历史 */
data class SearchUiState(
    /** 已提交的检索词（trim 后） */
    val query: String = "",
    /** 输入时的搜索建议（来自 Bangumi，随输入防抖更新） */
    val suggestions: List<String> = emptyList(),
    /** 搜索结果 */
    val results: List<Anime> = emptyList(),
    /** 正在检索 */
    val isLoading: Boolean = false,
    /** 最近一次检索失败的原因；null 表示没有错误 */
    val errorMessage: String? = null,
    /** 搜索历史：最近提交的关键词在前，重复关键词只保留最新一次 */
    val history: List<String> = emptyList(),
)
