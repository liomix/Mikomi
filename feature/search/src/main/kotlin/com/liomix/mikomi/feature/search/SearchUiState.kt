package com.liomix.mikomi.feature.search

import com.liomix.mikomi.core.model.SearchHot

/** 搜索页状态：输入建议、搜索历史与热搜 */
data class SearchUiState(
    /** 输入时的搜索建议（来自 Bangumi，随输入防抖更新） */
    val suggestions: List<String> = emptyList(),
    /** 正在拉这一趟建议：建议区显示骨架屏 */
    val suggestionsLoading: Boolean = false,
    /** 搜索历史：最近提交的关键词在前，重复关键词只保留最新一次 */
    val history: List<String> = emptyList(),
    /** 热搜 · 日漫（Mikomi-Res `search-hot/search_hot.json`，按 sort 排好） */
    val hotJapanese: List<SearchHot> = emptyList(),
    /** 热搜 · 国漫（同上） */
    val hotChinese: List<SearchHot> = emptyList(),
    /** 热搜还没有任何本地数据：热搜区显示骨架卡片，拿到首份数据后换真实卡片 */
    val hotLoading: Boolean = true,
)
