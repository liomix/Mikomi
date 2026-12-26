package com.liomix.mikomi.feature.search.result

import com.liomix.mikomi.core.model.Anime

/** 搜索结果页状态：查询词、分页结果与加载态 */
data class SearchResultUiState(
    val query: String = "",
    /** 已累加的结果条目（服务端匹配度顺序；展示时由页面固定按首播年份从新到旧重排） */
    val items: List<Anime> = emptyList(),
    /** 首屏加载中（骨架网格） */
    val isLoading: Boolean = false,
    /** 正在加载下一页（网格尾部 loading） */
    val isLoadingMore: Boolean = false,
    /** 已到末页 */
    val endReached: Boolean = false,
    /** 首屏搜索失败时的原因；null 表示没有错误 */
    val errorMessage: String? = null,
)
