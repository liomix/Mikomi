package com.liomix.mikomi.feature.search.shared

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import com.liomix.mikomi.core.component.SearchBox
import com.liomix.mikomi.core.component.SearchBoxDefaults
import com.liomix.mikomi.core.componentpro.searchPillFlight
import com.liomix.mikomi.core.theme.Theme

/** 搜索顶栏的固定规格：高度直接跟搜索框走，不再另立一个「视觉高度」 */
object SearchTopBarDefaults {
    val Height = SearchBoxDefaults.Height
}

/**
 * 搜索页顶栏内容：一条搜索框 + 右侧「搜索」文字动作，**没有返回按钮**（返回交给系统手势 / 返回键）。
 *
 * 只排控件、不画玻璃 —— 玻璃由宿主的 `BlurredTopBar` 统一铺（真实毛玻璃，含状态栏安全区）；
 * 横向留 `Theme.spacing.lg`，上下各留一档呼吸，玻璃底边不贴搜索框边线。
 *
 * 「搜索」是纯文字动作：无背景，所以按按钮规则不显示水波纹（只保留点击语义）；
 * 文字用主题色 `primary`，跟着色相旋钮与日 / 夜走。搜索框本身仍挂共享飞行边界，
 * 只在搜索框胶囊宽度内飞行，不把右侧文字一起带过去。
 *
 * @param state 搜索框文字状态，由页面持有
 * @param onSearch 提交搜索回调：键盘搜索键或点右侧「搜索」
 */
@Composable
internal fun SearchTopBar(
    state: TextFieldState,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = Theme.spacing.lg,
                end = Theme.spacing.lg,
                top = Theme.spacing.xs,
                bottom = Theme.spacing.sm,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 外层只负责让出左右呼吸；共享边界挂在搜索框本体上，
        // 这样起点（首页 40dp 胶囊）与终点（顶栏 40dp 胶囊）的边界完全同构
        SearchBox(
            state = state,
            placeholder = "搜索动漫",
            modifier = Modifier
                .weight(1f)
                .searchPillFlight(),
            onSearch = onSearch,
        )
        Spacer(Modifier.width(Theme.spacing.xs))
        Box(
            modifier = Modifier
                .clip(MaterialTheme.shapes.small)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    // 无背景的纯文字动作：不出水波纹，避免按在空白上像点了一块底
                    indication = null,
                    role = Role.Button,
                ) {
                    keyboard?.hide()
                    onSearch()
                }
                .padding(
                    horizontal = Theme.spacing.xs,
                    vertical = Theme.spacing.sm,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "搜索",
                style = MaterialTheme.typography.labelLarge,
                // 文字动作跟随主题色（primary），不写死颜色
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
        }
    }
}
