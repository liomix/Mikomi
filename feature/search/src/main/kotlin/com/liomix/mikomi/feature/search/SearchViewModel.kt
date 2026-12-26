package com.liomix.mikomi.feature.search

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@HiltViewModel
class SearchViewModel @Inject constructor() : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    /**
     * 提交检索词：收口当前搜索词并写入搜索历史（去重后置顶）；
     * 检索源接入后再在这里发起请求并回填 results。
     * trim 后为空的提交直接忽略，避免把纯空白当成一次检索。
     */
    fun search(query: String) {
        val keyword = query.trim()
        if (keyword.isBlank()) return
        _uiState.update { state ->
            state.copy(
                query = keyword,
                history = listOf(keyword) + state.history.filterNot { it == keyword },
            )
        }
    }

    /** 删除单条搜索历史（长按标签后的删除浮层） */
    fun removeHistory(keyword: String) {
        _uiState.update { state ->
            state.copy(history = state.history.filterNot { it == keyword })
        }
    }

    /** 清空全部搜索历史 */
    fun clearHistory() {
        _uiState.update { it.copy(history = emptyList()) }
    }
}
