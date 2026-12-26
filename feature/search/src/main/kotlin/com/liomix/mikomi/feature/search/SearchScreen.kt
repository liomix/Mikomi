package com.liomix.mikomi.feature.search

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.liomix.mikomi.core.component.SearchBox
import com.liomix.mikomi.core.layout.BaseLayout
import com.liomix.mikomi.core.layout.shell.TopBar

/**
 * 搜索页：顶部返回 + 搜索输入框；结果区待接入搜索源后按结果列表填充。
 *
 * 输入框文本归本页的 `TextFieldState` 持有，提交（键盘搜索）时把词交给
 * [SearchViewModel.search]；后续结果与加载态直接从 [SearchViewModel.uiState] 收集。
 */
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val queryState = rememberTextFieldState()

    BaseLayout(
        modifier = modifier,
        topBar = { TopBar(title = "搜索", onBack = onBack) },
    ) {
        SearchBox(
            state = queryState,
            placeholder = "搜索动漫",
            modifier = Modifier.fillMaxWidth(),
            onSearch = { viewModel.search(queryState.text.toString()) },
        )
    }
}
