package com.liomix.mikomi.feature.map.shared

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.liomix.mikomi.core.component.SearchBox
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.feature.map.data.MapSearchHit

/** 搜索框占位：说清能搜什么，比一句「搜索」有用 */
private const val PLACEHOLDER = "搜索作品、城市"

/** 建议面板展开/收起时的起始缩放：从搜索框底边长出来，不要从屏幕正中放大 */
private const val SuggestionScale = 0.96f

/**
 * 巡礼页顶部的搜索面板：[SearchBox] + 展开时的建议列表。
 *
 * ## 它只管排版，不管搜索
 * 「聚焦未输入 → 最近更新、输入 → 关键词检索」那套逻辑留在页面里：它要跨 JSBridge
 * 问 WebView，属于「数据从哪来」，不是「长什么样」。这里只收结果。
 * 同理，**面板何时展开也由页面算一次**（`focused || 输入非空`）传进来 ——
 * 页面自己也要用这个值：返回键要先收起搜索、地图上还要铺一层「点空白收起」的判定区。
 * 组件里再算一遍就等于给同一条规则开了第二个来源。
 *
 * ## 状态栏只让搜索框避
 * 地图是铺到状态栏底下的（沉浸感全在那一块），所以内缩不能加在地图上，只能加在这里：
 * 面板自带 `statusBars`，它不会钻到时钟底下，而地图仍然画满整屏。
 *
 * @param state 输入框状态，由页面持有 —— 搜索逻辑要读同一个
 * @param active 建议面板是否展开
 * @param hits 建议条目
 * @param searching 是否正在检索
 * @param ready 页面脚本是否就绪
 * @param onFocusChanged 聚焦变化，页面据此更新自己的 `active`
 * @param onSearch 按下输入法「搜索」
 * @param onHitClick 点了某条建议
 * @param onSearchBoxBottom 搜索框底边在根坐标里的位置（dp）：地图里站点那排作品筛选圆头像
 *   要摆在搜索框正下方，页面拿它告诉 WebView
 */
@Composable
fun MapSearchBox(
    state: TextFieldState,
    active: Boolean,
    hits: List<MapSearchHit>,
    searching: Boolean,
    ready: Boolean,
    onFocusChanged: (Boolean) -> Unit,
    onSearch: () -> Unit,
    onHitClick: (MapSearchHit) -> Unit,
    onSearchBoxBottom: (Dp) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    Column(
        modifier = modifier
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = Theme.spacing.md, vertical = Theme.spacing.sm),
    ) {
        SearchBox(
            state = state,
            placeholder = PLACEHOLDER,
            onFocusChanged = onFocusChanged,
            onSearch = onSearch,
            modifier = Modifier.onGloballyPositioned { coordinates ->
                onSearchBoxBottom(with(density) { coordinates.boundsInRoot().bottom.toDp() })
            },
        )
        AnimatedVisibility(
            visible = active,
            enter = fadeIn(tween(Theme.motion.quickMs)) +
                scaleIn(
                    animationSpec = tween(Theme.motion.standardMs),
                    initialScale = SuggestionScale,
                    transformOrigin = TransformOrigin(0.5f, 0f),
                ),
            exit = fadeOut(tween(Theme.motion.quickMs)) +
                scaleOut(
                    animationSpec = tween(Theme.motion.quickMs),
                    targetScale = SuggestionScale,
                    transformOrigin = TransformOrigin(0.5f, 0f),
                ),
            modifier = Modifier.padding(top = Theme.spacing.sm),
        ) {
            MapSearchSuggestions(
                query = state.text.toString(),
                hits = hits,
                searching = searching,
                ready = ready,
                onHitClick = onHitClick,
            )
        }
    }
}
