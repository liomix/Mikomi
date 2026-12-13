package com.liomix.mikomi.core.layout.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.designsystem.IconSize
import com.liomix.mikomi.core.designsystem.Theme

private val TopBarHeight: Dp = 56.dp
private val SlotSize: Dp = 48.dp

/**
 * 顶栏：左侧 iOS 样式的返回箭头、标题居中、右侧预留两个按钮位。
 *
 * 「预留」是字面意思：两个槽位即使空着也占满宽度，标题才永远停在屏幕正中。
 * 如果槽位按内容测宽，加了按钮标题就会偏 —— 这是顶栏最常见的错位来源。
 *
 * 状态栏区域不在这里处理：`BaseScreen` 统一按 `SafeDrawing` 让位，顶栏只是它下面的第一行。
 * 自己塞 `statusBarsPadding()` 会在「骨架里」和「整屏页里」两种用法下各错一次。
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
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(SlotSize),
            ) {
                MikomiIcon(
                    source = IconSource.Back,
                    contentDescription = "返回",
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
