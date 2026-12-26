package com.liomix.mikomi.feature.search

/** 搜索页状态：输入建议与搜索历史 */
data class SearchUiState(
    /** 输入时的搜索建议（来自 Bangumi，随输入防抖更新） */
    val suggestions: List<String> = emptyList(),
    /** 正在拉这一趟建议：建议区显示骨架屏 */
    val suggestionsLoading: Boolean = false,
    /** 搜索历史：最近提交的关键词在前，重复关键词只保留最新一次 */
    val history: List<String> = emptyList(),
)
