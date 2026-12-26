package com.liomix.mikomi.core.layout.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.IconButton
import com.liomix.mikomi.core.component.IconButtonStyle
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme

/** 常规顶栏的高度与槽位宽：槽位即使空着也占满宽度，标题才永远停在屏幕正中 */
private val TopBarHeight: Dp = 56.dp
private val SlotSize: Dp = 48.dp

/**
 * 常规页面的顶栏内容：左侧返回箭头、居中标题、右侧两个按钮位。
 *
 * 「预留」是字面意思：两个槽位即使空着也占满宽度，标题才永远停在屏幕正中。
 * 如果槽位按内容测宽，加了按钮标题就会偏 —— 这是顶栏最常见的错位来源。
 *
 * 它只管「栏长什么样」：不铺玻璃（`BaseLayout` 交给 `BlurredTopBar`），
 * 也不避状态栏（玻璃宿主统一避让）。页面自己的顶栏（首页、个人页）留在各自 feature，
 * 同样只写内容，塞进 `BlurredTopBar` 的 `bar` 槽即可，不要各写一套玻璃。
 */
@Composable
fun TopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    firstAction: (@Composable () -> Unit)? = null,
    secondAction: (@Composable () -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(TopBarHeight)
            .padding(horizontal = Theme.spacing.xs),
    ) {
        if (onBack != null) {
            IconButton(
                contentDescription = "返回",
                onClick = onBack,
                style = IconButtonStyle.Plain,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(SlotSize),
            ) {
                MikomiIcon(
                    source = IconSource.Back,
                    contentDescription = null,
                    size = IconSize.Large,
                )
            }
        }

        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            // 左右各让出两个槽位：留得对称，标题才是几何居中而不是「看着差不多居中」
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = SlotSize * 2),
        )

        Row(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .height(SlotSize),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ActionSlot(action = firstAction)
            ActionSlot(action = secondAction)
        }
    }
}

@Composable
private fun ActionSlot(action: (@Composable () -> Unit)?) {
    Box(modifier = Modifier.size(SlotSize), contentAlignment = Alignment.Center) {
        action?.invoke()
    }
}
