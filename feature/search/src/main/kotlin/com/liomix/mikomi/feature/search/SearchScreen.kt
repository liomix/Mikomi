package com.liomix.mikomi.feature.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.layout.shell.BlurredTopBar
import com.liomix.mikomi.core.model.AnimePreview
import com.liomix.mikomi.core.model.CoverShape
import com.liomix.mikomi.core.model.SearchHotCategory
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.core.componentpro.OverscrollContainer
import com.liomix.mikomi.feature.search.shared.SearchHistory
import com.liomix.mikomi.feature.search.shared.SearchHot
import com.liomix.mikomi.feature.search.shared.SearchSuggestionList
import com.liomix.mikomi.feature.search.shared.SearchTopBar

/**
 * 搜索页：顶栏是常驻真实毛玻璃，里面放搜索框与右侧「搜索」，没有返回按钮。
 *
 * 顶栏玻璃宿主管安全区与取景；栏的玻璃始终为实（`barAlpha = { 1f }`）——搜索页停在顶部时
 * 也该看得见那块毛玻璃，不像内容页要等正文滚到栏下才渐显。
 *
 * 内容区随输入切换：
 * - 输入为空：上半是搜索历史（长按删除 / 两行收纳 / 清空），下半是「Mikomi热搜」——
 *   标题行右侧「日漫 / 国漫」胶囊 TabBar，下面宽幅模糊封面卡片；
 * - 输入非空：显示 Bangumi 搜索建议，匹配片段用主题色标出；点建议直接提交搜索；
 * - 提交（键盘搜索键、右侧「搜索」、点历史 / 建议）统一走 [submit]：记入历史并跳到结果页。
 *
 * 返回语义：
 * - 正在输入（建议列表显示中）时按返回：只清空输入、退回搜索页初始态（历史区），不退出搜索页；
 * - 搜索页初始态再按返回：才由导航 pop 回上一页（结果页返回或退出搜索页）；
 * - 结果页（二级）压在搜索页之上，返回只是 pop 回这一页；输入框草稿归 ViewModel 持有，
 *   提交出去后在搜索页离场时结算清空 —— 结果页返回时是初始态（空输入 + 历史），
 *   不会停留在刚提交词的搜索建议上；退场动画里框内仍保留提交词。
 *
 * @param onSearch 提交搜索回调：带着最终关键词导航到搜索结果二级页
 * @param onAnimeClick 点热搜卡片：进入详情
 * @param onBackTakenChange 这一下返回是否由页面接管（建议列表显示中）：
 *   宿主据此让开，否则宿主更晚注册的返回处理器会先把搜索页弹掉
 */
@Composable
fun SearchScreen(
    onSearch: (String) -> Unit,
    onAnimeClick: (AnimePreview) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
    onBackTakenChange: (Boolean) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // 草稿由 ViewModel 持有：跟返回栈里的页面实例同寿命，不随组合生灭
    val queryState = viewModel.draft
    val typed by remember { derivedStateOf { queryState.text.toString() } }
    var hotCategory by rememberSaveable { mutableStateOf(SearchHotCategory.Japanese) }

    // 输入变化交给 ViewModel 防抖拉建议；清空输入会立刻清候选
    LaunchedEffect(typed) { viewModel.onQueryChange(typed) }

    // 建议显示中（输入非空）时返回先清输入 → 回到历史区，而不是退出搜索页
    val dismissingSuggestions = typed.isNotBlank()
    BackHandler(enabled = dismissingSuggestions) { queryState.clearText() }
    LaunchedEffect(dismissingSuggestions) { onBackTakenChange(dismissingSuggestions) }

    // 搜索页离场（转场结束、离开组合）时结算草稿：已提交的草稿在这里作废并清空，
    // 返回时重新进入组合就是空输入 —— 不依赖 onDispose 的内存保存顺序，也不在退场动画里闪空框；
    // 同时把「返回归我」还给宿主
    DisposableEffect(viewModel) {
        onDispose {
            viewModel.settleDraft()
            onBackTakenChange(false)
        }
    }

    // 唯一的提交入口：把最终词落回输入框（退场动画里显示的词与结果页一致）、记历史、交给导航去结果页
    val submit: (String) -> Unit = { raw ->
        val keyword = raw.trim()
        if (keyword.isNotEmpty()) {
            queryState.setTextAndPlaceCursorAtEnd(keyword)
            viewModel.search(keyword)
            onSearch(keyword)
        }
    }

    BlurredTopBar(
        modifier = modifier.fillMaxSize(),
        barAlpha = { 1f },
        bar = {
            SearchTopBar(
                state = queryState,
                onSearch = { submit(queryState.text.toString()) },
            )
        },
    ) { barHeight ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Theme.layer.base)
                // 内容区从栏底开始排（让掉栏高，含状态栏）；左右与底按页面安全区避让
                .padding(top = barHeight)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                    ),
                ),
        ) {
            if (typed.isNotBlank()) {
                // 建议区自带滚动、左右留白与骨架屏：正在拉建议时铺骨架，拿到候选换建议行
                SearchSuggestionList(
                    suggestions = state.suggestions,
                    isLoading = state.suggestionsLoading,
                    query = typed,
                    onSuggestionClick = { suggestion -> submit(suggestion) },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // 历史区与建议区共用同一套可滚动容器：短内容也有滚动余量，下拉有系统过度滚动拉扯感，
                // 展开很多标签时也能滚得动
                OverscrollContainer(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Theme.spacing.xl),
                    contentPadding = PaddingValues(horizontal = Theme.spacing.lg, vertical = Theme.spacing.md),
                ) {
                    SearchHistory(
                        history = state.history,
                        onSearch = { keyword -> submit(keyword) },
                        onDelete = viewModel::removeHistory,
                        onClear = viewModel::clearHistory,
                    )
                    SearchHot(
                        selectedCategory = hotCategory,
                        onCategorySelect = { hotCategory = it },
                        items = when (hotCategory) {
                            SearchHotCategory.Japanese -> state.hotJapanese
                            SearchHotCategory.Chinese -> state.hotChinese
                        },
                        // 热搜卡片是宽幅运营图（17:6）：放进 banner 位并显式声明封面形态为 Wide，
                        // 详情端据此走边界飞行，而不是把宽图硬缩进 2:3 封面框
                        onItemClick = { hot ->
                            onAnimeClick(
                                AnimePreview(
                                    animeId = hot.animeId,
                                    title = hot.title,
                                    bannerUrl = hot.coverUrl,
                                    coverShape = CoverShape.Wide,
                                ),
                            )
                        },
                        isLoading = state.hotLoading,
                    )
                }
            }
        }
    }
}
