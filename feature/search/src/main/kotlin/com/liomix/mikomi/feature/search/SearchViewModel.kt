package com.liomix.mikomi.feature.search

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liomix.mikomi.core.data.repository.SearchHistoryRepository
import com.liomix.mikomi.core.data.repository.SearchHotRepository
import com.liomix.mikomi.core.data.repository.SearchRepository
import com.liomix.mikomi.core.model.SearchHot
import com.liomix.mikomi.core.model.SearchHotCategory
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 热搜两栏：按分类把本地缓存拆成日漫 / 国漫，各自保持 sort 顺序 */
private data class HotFeed(
    val japanese: List<SearchHot> = emptyList(),
    val chinese: List<SearchHot> = emptyList(),
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    searchRepository: SearchRepository,
    private val historyRepository: SearchHistoryRepository,
    private val searchHotRepository: SearchHotRepository,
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

    /** 热搜来自 Mikomi-Res 静态资源：订阅本地缓存，按分类分栏 */
    private val hotFeed: Flow<HotFeed> = searchHotRepository.observeSearchHot()
        .map { list -> list.splitHot() }

    /**
     * 页面状态 = 建议（加载器）+ 历史（持久仓储）+ 热搜（本地缓存）。
     *
     * 历史来自 [SearchHistoryRepository]：它跨页面、跨启动存活，退出搜索页回首页再进来不会丢。
     * 热搜由 [SearchHotRepository] 缓存优先：首帧先读 Room，没有本地数据时热搜区显示骨架，
     * 自动首载（或手动刷新）成功回写后自然切到卡片。
     */
    val uiState: StateFlow<SearchUiState> = combine(
        suggestionLoader.suggestions,
        suggestionLoader.isLoading,
        historyRepository.history,
        hotFeed,
    ) { suggestions, loading, history, hot ->
        SearchUiState(
            suggestions = suggestions,
            suggestionsLoading = loading,
            history = history,
            hotJapanese = hot.japanese,
            hotChinese = hot.chinese,
            hotLoading = hot.japanese.isEmpty() && hot.chinese.isEmpty(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SearchUiState(history = historyRepository.history.value),
    )

    init {
        // 首次进入按 TTL 决定是否联网：本地缓存仍新就不发请求
        viewModelScope.launch { searchHotRepository.refreshSearchHot(force = false) }
    }

    /**
     * 下拉刷新热搜：强制忽略缓存 TTL 重新拉 Mikomi 静态 JSON；
     * 只刷新热搜卡片数据，不动搜索历史与当前建议。
     */
    suspend fun refreshHot() {
        searchHotRepository.refreshSearchHot(force = true)
    }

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

/** 按分类分栏：保持仓库给好的展示顺序，不在这里再排序或截断 */
private fun List<SearchHot>.splitHot(): HotFeed = HotFeed(
    japanese = filter { it.category == SearchHotCategory.Japanese },
    chinese = filter { it.category == SearchHotCategory.Chinese },
)
