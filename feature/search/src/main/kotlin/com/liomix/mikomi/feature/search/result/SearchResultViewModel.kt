package com.liomix.mikomi.feature.search.result

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.data.repository.SearchRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 搜索结果页 ViewModel：首屏加载、分页加载与首播年份排序方向。
 *
 * 真实的排序在页面按首播年份重排已加载条目（[SearchResultUiState.newestFirst]，默认最新在前）；
 * 这里只持有方向开关与分页游标。同一关键词重复 `load` 不重复请求（页面重组 / 配置变更保留结果）；
 * 已加载结果按 id 去重追加，翻页失败保留现有列表，等用户继续滚动再试。
 */
@HiltViewModel
class SearchResultViewModel @Inject constructor(
    private val searchRepository: SearchRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchResultUiState())
    val uiState: StateFlow<SearchResultUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null
    private var loadedQuery: String? = null
    private var nextOffset: Int = 0

    /** 页面进入 / 查询词变化时调用：同一关键词只加载首屏一次 */
    fun load(query: String) {
        val keyword = query.trim()
        if (keyword.isEmpty()) {
            loadJob?.cancel()
            loadMoreJob?.cancel()
            loadedQuery = null
            nextOffset = 0
            _uiState.value = SearchResultUiState()
            return
        }
        if (loadedQuery == keyword) return
        loadedQuery = keyword
        loadJob?.cancel()
        loadMoreJob?.cancel()
        nextOffset = 0
        val newestFirst = _uiState.value.newestFirst
        _uiState.value = SearchResultUiState(
            query = keyword,
            isLoading = true,
            newestFirst = newestFirst,
        )
        loadJob = viewModelScope.launch { fetchFirst(keyword) }
    }

    /** 失败重试：清掉错误并重新拉当前关键词的第一页 */
    fun retry() {
        val keyword = _uiState.value.query
        if (keyword.isBlank()) return
        loadJob?.cancel()
        loadMoreJob?.cancel()
        nextOffset = 0
        _uiState.update {
            it.copy(
                items = emptyList(),
                total = 0,
                isLoading = true,
                isLoadingMore = false,
                endReached = false,
                errorMessage = null,
            )
        }
        loadJob = viewModelScope.launch { fetchFirst(keyword) }
    }

    /** 触底继续加载下一页；首屏加载中 / 正在翻页 / 已到末页直接忽略 */
    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || state.endReached) return
        val keyword = state.query
        if (keyword.isBlank()) return
        _uiState.update { it.copy(isLoadingMore = true) }
        loadMoreJob = viewModelScope.launch {
            when (val result = searchRepository.searchAnime(keyword, offset = nextOffset)) {
                is DataResult.Success -> {
                    val page = result.value
                    val seenIds = _uiState.value.items.mapTo(HashSet()) { it.id }
                    val appended = page.items.filter { seenIds.add(it.id) }
                    nextOffset = page.nextOffset
                    _uiState.update { current ->
                        current.copy(
                            items = current.items + appended,
                            total = if (page.total > 0) page.total else current.total,
                            isLoadingMore = false,
                            endReached = page.endReached,
                        )
                    }
                }
                is DataResult.Failure -> {
                    // 翻页失败保留已加载内容，不把整页打成错误态；下次触底再试
                    _uiState.update { it.copy(isLoadingMore = false) }
                }
            }
        }
    }

    /** 切换首播年份排序方向：默认最新在前，点一下在最新 / 最早间切换 */
    fun toggleSort() {
        _uiState.update { it.copy(newestFirst = !it.newestFirst) }
    }

    private suspend fun fetchFirst(keyword: String) {
        when (val result = searchRepository.searchAnime(keyword, offset = 0)) {
            is DataResult.Success -> {
                val page = result.value
                nextOffset = page.nextOffset
                _uiState.update {
                    it.copy(
                        items = page.items.distinctBy { item -> item.id },
                        total = page.total,
                        isLoading = false,
                        isLoadingMore = false,
                        endReached = page.endReached,
                        errorMessage = null,
                    )
                }
            }
            is DataResult.Failure -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.error.message ?: "搜索失败",
                    )
                }
            }
        }
    }
}
