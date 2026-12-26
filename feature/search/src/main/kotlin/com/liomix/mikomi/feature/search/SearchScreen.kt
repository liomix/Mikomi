package com.liomix.mikomi.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.layout.shell.BlurredTopBar
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.feature.search.shared.SearchHistory
import com.liomix.mikomi.feature.search.shared.SearchSuggestion
import com.liomix.mikomi.feature.search.shared.SearchTopBar

/**
 * 搜索页：顶栏是常驻真实毛玻璃，里面放搜索框与右侧「搜索」，没有返回按钮。
 *
 * 顶栏玻璃宿主管安全区与取景；栏的玻璃始终为实（`barAlpha = { 1f }`）——搜索页停在顶部时
 * 也该看得见那块毛玻璃，不像内容页要等正文滚到栏下才渐显。
 *
 * 内容区随输入切换：
 * - 输入为空：显示搜索历史（长按删除 / 两行收纳 / 清空）；
 * - 输入非空：显示 Bangumi 搜索建议，匹配片段用主题色标出；点建议直接提交搜索；
 * - 提交（键盘搜索键、右侧「搜索」、点历史 / 建议）统一走 [submit]：记入历史并跳到结果页。
 *
 * @param onSearch 提交搜索回调：带着最终关键词导航到搜索结果二级页
 */
@Composable
fun SearchScreen(
    onSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val queryState = rememberTextFieldState()
    val typed by remember { derivedStateOf { queryState.text.toString() } }

    // 输入变化交给 ViewModel 防抖拉建议；清空输入会立刻清候选
    LaunchedEffect(typed) { viewModel.onQueryChange(typed) }

    // 唯一的提交入口：回填输入框、写入历史、交给导航去结果页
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Theme.spacing.lg, vertical = Theme.spacing.md),
            ) {
                if (typed.isNotBlank()) {
                    state.suggestions.forEach { suggestion ->
                        SearchSuggestion(
                            keyword = suggestion,
                            query = typed,
                            onClick = { submit(suggestion) },
                        )
                    }
                } else {
                    SearchHistory(
                        history = state.history,
                        onSearch = { keyword -> submit(keyword) },
                        onDelete = viewModel::removeHistory,
                        onClear = viewModel::clearHistory,
                    )
                }
            }
        }
    }
}
