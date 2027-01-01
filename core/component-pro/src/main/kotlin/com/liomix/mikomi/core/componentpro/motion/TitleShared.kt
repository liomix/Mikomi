package com.liomix.mikomi.core.componentpro.motion

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape

/**
 * Title 标题族：条目级标题的共享边界（网格卡片标题 ⇄ 网格卡片标题、横幅标题 ⇄ 详情标题）。
 *
 * 两端是各自渲染的文本 / 艺术字，只共享边界、内容在边界末段换画；key 为 `title:<入口归属>`，
 * 与同条目封面 / 横幅同属一个条目，不同家族的 key 互不串台。
 * 详情只对宽幅入口（Banner）发 key（`sharedElementKey.takeIf { coverShape == Wide }`），封面网格页之间互配。
 *
 * @param sharedElementKey 入口发给具体条目的归属 key；null 不登记，退化为普通标题
 */
@Composable
fun Modifier.sharedTitleElement(sharedElementKey: String?): Modifier {
    if (sharedElementKey == null) return this
    val (enter, exit) = rememberSharedContentSwap()
    return sharedBoundsNode(
        key = SharedKeys.title(sharedElementKey),
        shape = RectangleShape,
        boundsTransform = rememberSharedElementBoundsTransform(),
        enter = enter,
        exit = exit,
    )
}
