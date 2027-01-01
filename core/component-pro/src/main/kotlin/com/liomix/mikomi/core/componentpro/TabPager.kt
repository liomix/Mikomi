package com.liomix.mikomi.core.componentpro

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.TabBar
import com.liomix.mikomi.core.component.TabBarDefaults
import com.liomix.mikomi.core.component.TabBarHost
import com.liomix.mikomi.core.component.TabBarStyle
import com.liomix.mikomi.core.component.rememberTabBarState
import com.liomix.mikomi.core.component.tabSwipe
import kotlin.math.abs

/**
 * 标签页容器：标签栏 + 可左右滑动切页的内容区，页面级的唯一入口。
 *
 * 「左右滑内容切页、指示器跟手、松手吸附 / 甩动切页」整套行为收在这里，页面只声明一次
 * 标签、选中项与内容（栏由本组件用 [TabBar] 渲染，不再另写一个 TabBar）：
 * - 点标签、拖标签栏、滑内容区三条入口最终都走同一个 [onSelect]，选中态始终只有外部这一个真相；
 * - 标签栏与内容区共用同一份连续位置状态：拖动时指示器液体跟手，松手从当前位置弹簧落位；
 * - **L3 页内组件动效 · 分页切换（双向连续运动）**：同一份连续位置也驱动内容区 —— 往左切、往右切、拖动跟手、
 *   松手回弹都由这一条连续状态推出来，不拆成两套入场 / 退场动画。相对选中标签的偏移决定方向轻移
 *   （最大 [TabContentShiftDistance]）与淡入：拖动时当前内容跟手微退，点击 / 松手切换后新内容从对应一侧
 *   滑入并随同一根弹簧落稳；只在绘制层更新，不重组、不重排，也不重播区域入场（L2）的“只播一次”；
 * - 横向手势只接管横向，纵向照旧留给内容自己的滚动容器；
 * - 栏的视觉（轨道框 / 毛玻璃栏 / 下划线）由 [style] 整体决定，玻璃栏体由 [TabBar] 自带，调用方不再包容器；
 * - 页面特有外壳（如个人页居中定宽留白）才用 [barContainer]，只包裹栏、不包内容。
 *
 * 尺寸语义：栏按自身高度占位；整体高度有界时内容区填满栏以下的剩余空间
 * （例如评论列表这种自带滚动的页），在无界滚动容器里按内容自适应高度
 * （例如套在 `BaseLayout` 滚动列里的概览 / 主创页）。
 *
 * @param tabs 标签名：栏的文案与滑动边界共用这一份事实
 * @param selectedIndex 当前选中项，越界会被夹进范围
 * @param onSelect 点击标签、拖动落点或甩动切页时回调目标下标
 * @param modifier 整体修饰符（页面里的位置；通常不需要额外指定高度，由约束自然决定）
 * @param style 标签栏完整视觉：轨道框胶囊（Pill）/ 毛玻璃胶囊（GlassPill）/ 底部短线（Underline）
 * @param height 标签栏高度（指示器、内容居中、内容区剩余高度都由它推出来）
 * @param width 标签栏宽度；不传铺满可用宽度，传了固定宽度（居中、留白等由 [barContainer] 负责）
 * @param cornerRadius 标签栏外层容器圆角，仅胶囊样式生效，默认两端半圆
 * @param contentModifier 内容区域的修饰符（例如个人页给固定内容高度）
 * @param barContainer 标签栏外壳槽：只把栏包一层（定宽、留白），不要多放别的子项；玻璃栏已由样式自带
 * @param tabContent 自定义标签条目（如图标 + 文字），着色由 [TabBar] 按离指示器的距离统一处理；不传只显示 [tabs] 文字
 * @param content 当前选中项的内容
 */
@Composable
fun TabPager(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    style: TabBarStyle = TabBarStyle.Pill,
    height: Dp = TabBarDefaults.Height,
    width: Dp = Dp.Unspecified,
    cornerRadius: Dp = Dp.Unspecified,
    contentModifier: Modifier = Modifier,
    barContainer: @Composable (bar: @Composable () -> Unit) -> Unit = { bar -> bar() },
    tabContent: (@Composable (index: Int) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    if (tabs.isEmpty()) return

    val lastIndex = tabs.lastIndex
    val selected = selectedIndex.coerceIn(0, lastIndex)
    val state = rememberTabBarState(selected)
    // 手势块活在 pointerInput 里，回调经状态取最新一份，避免闭包拿着首帧的 onSelect
    val select = rememberUpdatedState(onSelect)
    val contentShiftPx = with(LocalDensity.current) { TabContentShiftDistance.toPx() }

    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            barContainer {
                TabBar(
                    tabs = tabs,
                    selectedIndex = selected,
                    onSelect = onSelect,
                    style = style,
                    height = height,
                    width = width,
                    cornerRadius = cornerRadius,
                    content = tabContent,
                    host = TabBarHost.Paged(state),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(contentModifier)
                    .tabSwipe(
                        state = state,
                        selectedIndex = selected,
                        tabCount = tabs.size,
                        onSelect = { select.value(it) },
                    )
                    .tabContentMotion(
                        indicatorPosition = { state.indicatorPosition },
                        selectedIndex = selected,
                        shiftPx = contentShiftPx,
                    ),
            ) {
                content()
            }
        },
    ) { measurables, constraints ->
        val barPlaceable = measurables[0].measure(constraints.copy(minWidth = 0, minHeight = 0))
        // 高度有界时内容区填满栏以下的剩余高度；无界（外层在滚动）时按内容自适应
        val boundedHeight = constraints.hasBoundedHeight
        val bodyMaxHeight = if (boundedHeight) {
            (constraints.maxHeight - barPlaceable.height).coerceAtLeast(0)
        } else {
            Constraints.Infinity
        }
        val bodyPlaceable = measurables[1].measure(
            Constraints(
                minWidth = constraints.minWidth,
                maxWidth = constraints.maxWidth,
                minHeight = if (boundedHeight) bodyMaxHeight else 0,
                maxHeight = bodyMaxHeight,
            ),
        )
        val width = maxOf(barPlaceable.width, bodyPlaceable.width)
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = (barPlaceable.height + bodyPlaceable.height)
            .coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            barPlaceable.placeRelative(x = 0, y = 0)
            bodyPlaceable.placeRelative(x = 0, y = barPlaceable.height)
        }
    }
}

/**
 * L3 页内组件动效（分页切换）的内容区动效：双向连续，只在绘制阶段读指示器的连续位置。
 *
 * 相对选中标签的偏移 `indicatorPosition - selectedIndex` 同时决定轻移方向与淡出程度；
 * 点击 / 松手后选中项先变、指示器弹簧追上来，新内容因此从对应一侧滑入并落稳。
 */
private fun Modifier.tabContentMotion(
    indicatorPosition: () -> Float,
    selectedIndex: Int,
    shiftPx: Float,
): Modifier = graphicsLayer {
    val indicatorLag = (indicatorPosition() - selectedIndex).coerceIn(-1f, 1f)
    translationX = -indicatorLag * shiftPx
    alpha = 1f - abs(indicatorLag) * TabContentFadeAtFullOffset
}

/** 内容区切换时的方向轻移距离：只做方向暗示，不把整页当轮播搬走 */
private val TabContentShiftDistance: Dp = 16.dp

/** 内容区偏离选中标签一格时最多淡掉的比例：拖动中途仍看得清当前内容 */
private const val TabContentFadeAtFullOffset = 0.6f
