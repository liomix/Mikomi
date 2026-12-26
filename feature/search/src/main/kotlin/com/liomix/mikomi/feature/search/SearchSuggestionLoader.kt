package com.liomix.mikomi.feature.search

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.data.repository.SearchRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 输入防抖：等用户停手再请求建议，避免每个字都打一次 Bangumi */
private const val SuggestionDebounceMillis = 240L

/**
 * 搜索建议加载器：输入变化时防抖拉 Bangumi 候选，只留最后一次输入的结果。
 *
 * 搜索页与结果页都从同一个搜索框输入，共用这一套节奏与取消规则；
 * 两个 ViewModel 各持一个实例、只读它的 [suggestions] 流，不再各写一份防抖逻辑。
 */
internal class SearchSuggestionLoader(
    private val repository: SearchRepository,
    private val scope: CoroutineScope,
) {
    private val _suggestions = MutableStateFlow<List<String>>(emptyList())
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    /** 正在等的这一趟建议（防抖 + 请求）：骨架屏据此显示，直到拿到候选或失败 */
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    /** 当前建议请求；输入变化时取消上一趟，只留最后一次输入的结果 */
    private var job: Job? = null

    /**
     * 输入变化：防抖后拉搜索建议；清空输入立刻清空候选并取消在途请求。
     * 请求失败只清空建议，不打断输入（错误态留给真正的搜索提交）。
     */
    fun onQueryChange(input: String) {
        val keyword = input.trim()
        job?.cancel()
        // 换词瞬间先撤掉上一批候选：旧关键词对应的建议不能继续挂在新的高亮下
        if (_suggestions.value.isNotEmpty()) _suggestions.value = emptyList()
        if (keyword.isEmpty()) {
            _isLoading.value = false
            return
        }
        _isLoading.value = true
        job = scope.launch {
            delay(SuggestionDebounceMillis)
            when (val result = repository.getSuggestions(keyword)) {
                is DataResult.Success -> _suggestions.value = result.value
                is DataResult.Failure -> _suggestions.value = emptyList()
            }
            _isLoading.value = false
        }
    }

    /** 不再处于「正在输入」态（提交 / 切换检索词 / 清空）：取消在途请求并清空候选 */
    fun clear() {
        job?.cancel()
        _isLoading.value = false
        if (_suggestions.value.isNotEmpty()) _suggestions.value = emptyList()
    }
}
