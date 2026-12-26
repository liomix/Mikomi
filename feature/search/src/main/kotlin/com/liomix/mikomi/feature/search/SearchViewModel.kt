package com.liomix.mikomi.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.data.repository.SearchRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 输入防抖：等用户停手再请求建议，避免每个字都打一次 Bangumi */
private const val SuggestionDebounceMillis = 240L

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val searchRepository: SearchRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    /** 当前建议请求；输入变化时取消上一趟，只留最后一次输入的结果 */
    private var suggestionJob: Job? = null

    /**
     * 输入框文字变化：防抖后拉搜索建议；清空输入立刻清空候选并取消在途请求。
     * 请求失败只清空建议，不打断输入（错误态留给真正的搜索提交）。
     */
    fun onQueryChange(input: String) {
        val keyword = input.trim()
        suggestionJob?.cancel()
        if (keyword.isEmpty()) {
            _uiState.update { it.copy(suggestions = emptyList()) }
            return
        }
        // 换词瞬间先撤掉上一批候选：旧关键词对应的建议不能继续挂在新的高亮下
        _uiState.update { it.copy(suggestions = emptyList()) }
        suggestionJob = viewModelScope.launch {
            delay(SuggestionDebounceMillis)
            when (val result = searchRepository.getSuggestions(keyword)) {
                is DataResult.Success -> _uiState.update { it.copy(suggestions = result.value) }
                is DataResult.Failure -> _uiState.update { it.copy(suggestions = emptyList()) }
            }
        }
    }

    /**
     * 提交检索词：收口当前搜索词并写入搜索历史（去重后置顶）；
     * 最终提交行为（记录历史 + 跳转结果页）由页面编排，这里只管输入侧状态。
     * trim 后为空的提交直接忽略，避免把纯空白当成一次检索。
     */
    fun search(query: String) {
        val keyword = query.trim()
        if (keyword.isBlank()) return
        suggestionJob?.cancel()
        _uiState.update { state ->
            state.copy(
                query = keyword,
                suggestions = emptyList(),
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
