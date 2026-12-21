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
import com.liomix.mikomi.core.designsystem.GlassRole
import com.liomix.mikomi.core.designsystem.Theme

/**
 * 容器：一块玻璃面，圆角、内边距齐全，纵向堆放内容。
 *
 * 全 App 唯一允许「自己决定底色和圆角」的地方 —— 页面里想要一张卡就套它，
 * 而不是各自 `Surface(color = ..., shape = ...)` 重写一遍。底色是玻璃材质，
 * 透明度跟着设置走（`Theme.glass.cardAlpha`），换材质只改 `Glass` 一处。
 *
 * 需要点击时传 [onClick]：走 `clickable`，ripple 裁在圆角里，角色与最小触控区都在。
 *
 * ## 内边距归谁管（**踩过一次，别再叠**）
 *
 * [contentPadding] 默认就给了 `spacing.lg`（16dp），**内容是「已经缩进过」的**。
 * 所以两种情况只有一种写法：
 *
 * - **默认**：内容直接放，不要再自己加横向内边距 —— 加了就是 16 + 16 = 32，
 *   标题和滑杆会比同屏另一张卡右移 16dp、窄 32dp，而且很难看出是哪边多给的。
 * - **要分段控制 / 要整行通栏**：把这里清成 `PaddingValues()`，内边距由各段自己给。
 *   通栏行（整行可点、水波纹要铺到卡片边缘）只能这么写：
 *
 * ```kotlin
 * Container(contentPadding = PaddingValues()) {
 *     Column(Modifier.padding(horizontal = spacing.lg, vertical = spacing.md)) { … } // 段落自己缩进
 *     Row(Modifier.fillMaxWidth().clickable { … }.padding(horizontal = spacing.lg)) // 通栏可点
 * }
 * ```
 *
 * 通栏行的圆角不用自己裁：`Container` 已经按 [shape] 剪过，水波纹到边上自然跟着圆角走。
 *
 * 卡片走 `GlassRole.Card`：假玻璃（不取景）、透明度跟设置走，可以一路透到 0。
 *
 * @param contentPadding 卡片给内容的内边距。子项要自己管内边距时必须传 `PaddingValues()`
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
