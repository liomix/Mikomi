package com.liomix.mikomi.feature.search

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liomix.mikomi.core.data.repository.SearchHistoryRepository
import com.liomix.mikomi.core.data.repository.SearchRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SearchViewModel @Inject constructor(
    searchRepository: SearchRepository,
    private val historyRepository: SearchHistoryRepository,
) : ViewModel() {

    /**
     * 搜索框草稿：一次输入的临时文本，归搜索页在返回栈里的实例持有（跟 ViewModel 同寿命，不随组合生灭）。
     *
     * 提交后草稿交给结果页，搜索页离场时由 [settleDraft] 收掉；返回一级页时重新进来就是空输入，
     * 页面自然落回历史区，而不是停在刚提交词的搜索建议上。
     */
    val draft = TextFieldState()

    /** 搜索建议：输入防抖由共享加载器管，规则与结果页完全一致 */
    private val suggestionLoader = SearchSuggestionLoader(searchRepository, viewModelScope)

    /** 草稿已随一次提交交出去：等搜索页离场时作废；没提交过的草稿（如旋转屏幕）保留 */
    private var draftSubmitted = false

    /**
     * 页面状态 = 建议（加载器）+ 历史（持久仓储）。
     *
     * 历史来自 [SearchHistoryRepository]：它跨页面、跨启动存活，退出搜索页回首页再进来不会丢。
     * 初始值直接取仓储热流当前值，进来第一帧就是已保存的历史。
     */
    val uiState: StateFlow<SearchUiState> = combine(
        suggestionLoader.suggestions,
        suggestionLoader.isLoading,
        historyRepository.history,
    ) { suggestions, loading, history ->
        SearchUiState(
            suggestions = suggestions,
            suggestionsLoading = loading,
            history = history,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SearchUiState(history = historyRepository.history.value),
    )

    /** 输入框文字变化：交给共享加载器防抖拉建议 */
    fun onQueryChange(input: String) = suggestionLoader.onQueryChange(input)

    /**
     * 提交检索词：写入搜索历史（去重后置顶），并把草稿标记为「已交出」——
     * 等搜索页离场时再由 [settleDraft] 清空，退场动画里框内仍保留这次提交的词。
     * trim 后为空的提交直接忽略，避免把纯空白当成一次检索。
     */
    fun search(query: String) {
        val keyword = query.trim()
        if (keyword.isBlank()) return
        draftSubmitted = true
        suggestionLoader.clear()
        viewModelScope.launch { historyRepository.record(keyword) }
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
        suggestionLoader.clear()
    }

    /** 删除单条搜索历史（长按标签直接删除） */
    fun removeHistory(keyword: String) {
        viewModelScope.launch { historyRepository.remove(keyword) }
    }

    /** 清空全部搜索历史 */
    fun clearHistory() {
        viewModelScope.launch { historyRepository.clear() }
    }
}
