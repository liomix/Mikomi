package com.liomix.mikomi.feature.search.result

import com.liomix.mikomi.core.model.Anime

/** 搜索结果页状态：查询词、分页结果、首播年份排序方向与加载态 */
data class SearchResultUiState(
    val query: String = "",
    /** 已累加的结果条目（服务端匹配度顺序；展示排序由页面按首播年份重排） */
    val items: List<Anime> = emptyList(),
    /** 命中总数：顶部「共 X 部」 */
    val total: Int = 0,
    /** 首屏加载中（骨架网格） */
    val isLoading: Boolean = false,
    /** 正在加载下一页（网格尾部 loading） */
    val isLoadingMore: Boolean = false,
    /** 已到末页 */
    val endReached: Boolean = false,
    /** 是否按首播年份从新到旧（默认最新在前） */
    val newestFirst: Boolean = true,
    /** 首屏搜索失败时的原因；null 表示没有错误 */
    val errorMessage: String? = null,
)
