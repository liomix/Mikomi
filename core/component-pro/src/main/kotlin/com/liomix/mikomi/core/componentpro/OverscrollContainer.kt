package com.liomix.mikomi.core.componentpro

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 让内容永远「比视口长一点点」，滚动范围因此恒大于 0。
 *
 * `verticalScroll` 只在「自己能滚」时才把剩余位移交给过度滚动效果
 * （`canScrollForward/Backward` 有一个为真）。内容不满一屏的页面 `maxValue = 0`，
 * 拉伸回弹会整个消失 —— 表现就是短页面「拉不动」、长页面才有拉扯感。
 * 垫 1dp 把 `maxValue` 从 0 变成 1dp 就够放行，多出来的滚动距离肉眼不可见。
 */
private val OverscrollSlop = 1.dp

/**
 * 可过度滚动的内容容器：垂直滚动；**内容不足一屏时下拉 / 上拉也能触发系统过度滚动**（拉伸的拉扯感）。
 *
 * 做法是在 [verticalScroll] 之外量出视口高度，再给内容加「视口 + [OverscrollSlop]」的高度下限，
 * 让 `canScrollForward/Backward` 至少有一个为真，平台 stretch 过度滚动才会被分发。
 * 内容真实超过一屏时照常滚动，不做截断；[contentPadding] 跟着内容一起滚（是内容内边距，
 * 不是撑住视口的边距）。组件不画底、不持状态，页面骨架（如 `BaseLayout`）与页面内容都能直接用。
 *
 * @param modifier 外层修饰符（通常传 `fillMaxSize()` 或 `fillMaxWidth()`；安全区避让也挂在这里）
 * @param scrollState 滚动状态；页面需要按滚动进度驱动顶栏等效果时从外部传入同一个状态
 * @param scrollable 是否由本容器滚动；页面内容自带滚动容器（Lazy 列表 / 网格）时传 false，避免双层同向滚动抢手势
 * @param verticalArrangement 内容子项间距
 * @param contentPadding 内容内边距
 * @param content 内容
 */
@Composable
fun OverscrollContainer(
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    scrollable: Boolean = true,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    contentPadding: PaddingValues = PaddingValues(),
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier = modifier) {
        val viewportHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (scrollable) Modifier.verticalScroll(scrollState) else Modifier)
                .then(
                    if (scrollable) Modifier.heightIn(min = viewportHeight + OverscrollSlop) else Modifier,
                )
                .padding(contentPadding),
            verticalArrangement = verticalArrangement,
            content = content,
        )
    }
}
