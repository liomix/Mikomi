package com.liomix.mikomi.core.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import com.liomix.mikomi.core.theme.GlassRole
import com.liomix.mikomi.core.theme.Theme

/**
 * 容器：玻璃卡片，圆角、内边距齐全，纵向堆放内容；全 App 卡片底色的唯一入口。
 * 玻璃走 `GlassRole.Card`（假玻璃、透明度跟设置走）；需要点击时传 [onClick]。
 *
 * [contentPadding] 默认已含 `spacing.lg`，内容不要再加一圈；通栏内容传 `PaddingValues()`
 * 并自行分段给内边距（圆角已裁好，水波纹自然跟着圆角）。
 *
 * @param shape 容器圆角，默认 `MaterialTheme.shapes.large`
 * @param contentPadding 卡片内容内边距
 * @param onClick 可选点击回调
 */
@Composable
fun Container(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    contentPadding: PaddingValues = PaddingValues(Theme.spacing.lg),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            ),
    ) {
        // 卡片背后是页面底色：糊一块纯色和原样画它是同一张图，不值得每张卡多一次离屏
        Glass(role = GlassRole.Card, modifier = Modifier.matchParentSize(), shape = shape)
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}
