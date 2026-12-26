package com.liomix.mikomi.feature.search

import com.liomix.mikomi.core.model.Anime

/** 搜索页状态：检索词、结果集与搜索历史（搜索源接入后由 ViewModel 推送结果） */
data class SearchUiState(
    /** 已提交的检索词（trim 后） */
    val query: String = "",
    /** 搜索结果 */
    val results: List<Anime> = emptyList(),
    /** 正在检索 */
    val isLoading: Boolean = false,
    /** 最近一次检索失败的原因；null 表示没有错误 */
    val errorMessage: String? = null,
    /** 搜索历史：最近提交的关键词在前，重复关键词只保留最新一次 */
    val history: List<String> = emptyList(),
)
