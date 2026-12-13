package com.liomix.mikomi.core.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import com.liomix.mikomi.core.designsystem.MikomiTheme

/**
 * 容器：一块有底、有圆角、有内边距的面，纵向堆放内容。
 *
 * 这是全 App 唯一允许「自己决定底色和圆角」的地方 —— 页面里想要一张卡，
 * 就套 Container，而不是各自 `Surface(color = ..., shape = ...)` 重写一遍。
 * 圆角与内边距的默认值来自令牌，所以它不会成为脱缰的第三套样式。
 *
 * 需要点击时传 [onClick]：它会走 Surface 的点击重载，ripple、无障碍角色、
 * 最小触控区的处理都是 Material 的，不用自己拼 clickable。
 */
@Composable
fun Container(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = contentColorFor(color),
    shape: Shape = MaterialTheme.shapes.large,
    contentPadding: PaddingValues = PaddingValues(MikomiTheme.spacing.lg),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (onClick == null) {
        Surface(
            modifier = modifier,
            shape = shape,
            color = color,
            contentColor = contentColor,
        ) {
            Body(contentPadding = contentPadding, content = content)
        }
    } else {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = color,
            contentColor = contentColor,
        ) {
            Body(contentPadding = contentPadding, content = content)
        }
    }
}

@Composable
private fun Body(
    contentPadding: PaddingValues,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.padding(contentPadding), content = content)
}
