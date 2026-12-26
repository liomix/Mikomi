package com.liomix.mikomi.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.liomix.mikomi.core.layout.shell.BlurredTopBar
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.feature.search.shared.SearchTopBar

/**
 * 搜索页：顶栏是常驻真实毛玻璃，里面只放一条搜索框，没有返回按钮。
 *
 * 玻璃宿主管安全区与取景：搜索框落在 `BlurredTopBar` 的 bar 槽里，
 * 栏的玻璃始终为实（`barAlpha = { 1f }`）——搜索页停在顶部时也该看得见那块毛玻璃，
 * 不像内容页要等正文滚到栏下才渐显。顶部占位由宿主量出的 `barHeight` 交给内容区。
 *
 * 内容区（搜索历史、Mikomi 热搜）后续再接入；先只占住页面底色与安全区让位。
 */
@Composable
fun SearchScreen(
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val queryState = rememberTextFieldState()

    BlurredTopBar(
        modifier = modifier.fillMaxSize(),
        barAlpha = { 1f },
        bar = {
            SearchTopBar(
                state = queryState,
                onSearch = { viewModel.search(queryState.text.toString()) },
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
            // 搜索历史 / Mikomi 热搜等后续内容直接落这里
        }
    }
}
