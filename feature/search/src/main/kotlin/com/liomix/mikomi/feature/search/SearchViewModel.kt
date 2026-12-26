package com.liomix.mikomi.feature.search

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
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

    /**
     * 搜索框草稿：一次输入的临时文本，归搜索页在返回栈里的实例持有（跟 ViewModel 同寿命，不随组合生灭）。
     *
     * 提交后草稿交给结果页，搜索页离场时由 [settleDraft] 收掉；返回一级页时重新进来就是空输入，
     * 页面自然落回历史区，而不是停在刚提交词的搜索建议上。
     */
    val draft = TextFieldState()

    /** 当前建议请求；输入变化时取消上一趟，只留最后一次输入的结果 */
    private var suggestionJob: Job? = null

    /** 草稿已随一次提交交出去：等搜索页离场时作废；没提交过的草稿（如旋转屏幕）保留 */
    private var draftSubmitted = false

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
     * 提交检索词：收口当前搜索词、写入搜索历史（去重后置顶），并把草稿标记为「已交出」——
     * 等搜索页离场时再由 [settleDraft] 清空，退场动画里框内仍保留这次提交的词。
     * trim 后为空的提交直接忽略，避免把纯空白当成一次检索。
     */
    fun search(query: String) {
        val keyword = query.trim()
        if (keyword.isBlank()) return
        suggestionJob?.cancel()
        draftSubmitted = true
        _uiState.update { state ->
            state.copy(
                suggestions = emptyList(),
                history = listOf(keyword) + state.history.filterNot { it == keyword },
            )
        }
    }

    /**
     * 搜索页离场（转场结束、离开组合）时结算草稿：已提交过的草稿在这里作废，
     * 清空输入与建议 —— 从结果页返回时一级页是初始态（历史区），不会闪出该词的搜索建议。
     * 未提交的草稿不动（例如旋转屏幕导致的组合重建，输入内容应当保留）。
     */
    fun settleDraft() {
        if (!draftSubmitted) return
        draftSubmitted = false
        draft.clearText()
        suggestionJob?.cancel()
        _uiState.update { it.copy(suggestions = emptyList()) }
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
