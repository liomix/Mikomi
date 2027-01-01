package com.liomix.mikomi.core.component

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.theme.GlassRole
import com.liomix.mikomi.core.theme.Theme
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 尺寸与手感系数：只放「差一档就表达不了」的区别 */
object TabBarDefaults {
    /** 只有文字时的高度，也是触控区下限 */
    val Height = 48.dp

    /** 胶囊到栏边界的距离，四面等距；横向只在自定义 `content` 时使用 */
    val IndicatorInset = 6.dp

    /** 纯文字时胶囊在文字两侧各撑出的量 */
    val IndicatorPadding = 16.dp

    /** 行进中胶囊最多多胖出 0.35 个格宽（「液体」那一下） */
    const val Stretch = 0.35f

    /** 松手快甩阈值：超过它按方向切相邻标签，否则看指示器是否越过半格 */
    val SwipeFlingVelocity = 400.dp

    /** GlassPill 胶囊透明度：叠在玻璃上只染色，不截断背后模糊 */
    const val GlassPillAlpha = 0.75f

    /** 强调色加深档：0 = `primaryContainer`，1 = `primary`（上限）；实心胶囊与下划线共用 */
    const val IndicatorDepth = 0.85f

    /** 下划线指示条的宽与高 */
    val UnderlineWidth = 24.dp
    val UnderlineHeight = 2.dp

    /** 下划线行进中最多拉长 0.2 个格宽，比胶囊克制以免扫到邻居 */
    const val UnderlineStretch = 0.2f
}

/**
 * 完整栏样式：容器、指示器与文字配色成对决定。
 * - [Pill]：卡片色轨道框 + 深色胶囊 + `onPrimary` 字（默认，无玻璃）；
 * - [GlassPill]：自带 `GlassRole.Bar` 毛玻璃栏体 + 浅色半透明胶囊 + `onPrimaryContainer` 字；
 * - [Underline]：无容器，深色短线与同色选中字；底部自带一条 `outlineVariant` 发丝分隔线，
 *   下划线指示条压在这条线上滑动（线先画、指示条后画 —— 指示条覆盖线的那一段，线像轨道、指示条像滑块）。
 */
enum class TabBarStyle {
    Pill,
    GlassPill,
    Underline,
}

/**
 * 使用语义：独立栏自建位置状态、松手落在哪格选哪格；
 * [Paged] 与整页滑动容器共享状态，栏上拖动只切相邻标签。
 */
sealed interface TabBarHost {
    data object Standalone : TabBarHost
    class Paged(val state: TabBarState) : TabBarHost
}

/** 胶囊与下划线共用的弹簧刚度：比 StiffnessLow 稍慢，液体拉得开也收得住 */
private const val IndicatorSpringStiffness = 170f

/** 胶囊落位弹簧：带速度衔接拖动惯性，阻尼 0.7 留一点软回弹 */
private val SelectionSpring: SpringSpec<Float> = spring(
    dampingRatio = 0.7f,
    stiffness = IndicatorSpringStiffness,
)

/** 下划线落位不回弹，速度与胶囊同档 */
private val UnderlineSpring: SpringSpec<Float> = spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = IndicatorSpringStiffness,
)

/**
 * 指示器的连续下标。拖动时 [dragTo] 直接写位置；松手、点击、外部改选中项统一 [springTo]，
 * 从当前位置起跳，不会先弹回原标签。选中项本身由调用方控制。
 */
@Stable
class TabBarState internal constructor(
    initialIndex: Int,
    private val scope: CoroutineScope,
) {
    /** 连续下标：拖动时等于指尖，松手后由弹簧接管 */
    var indicatorPosition by mutableFloatStateOf(initialIndex.toFloat())
        private set

    private var animation: Job? = null
    private var animationTarget: Float? = null

    internal fun dragTo(value: Float) {
        animation?.cancel()
        animationTarget = null
        indicatorPosition = value
    }

    internal fun springTo(
        target: Float,
        animationSpec: SpringSpec<Float> = SelectionSpring,
    ) {
        if (animation?.isActive == true && animationTarget == target) return
        animation?.cancel()
        animationTarget = target
        animation = scope.launch {
            animate(
                initialValue = indicatorPosition,
                targetValue = target,
                animationSpec = animationSpec,
            ) { value, _ -> indicatorPosition = value }
        }
    }
}

/** 供整页滑动宿主（`TabPager`）建共享状态；独立 [TabBar] 自己建，不用传 */
@Composable
fun rememberTabBarState(initialIndex: Int = 0): TabBarState {
    val scope = rememberCoroutineScope()
    return remember { TabBarState(initialIndex, scope) }
}

/**
 * 标签栏：指示器在标签间滑动，支持按住拖动与松手落位；三种样式各自自带容器。
 *
 * 指示器几何与文字着色只在绘制阶段读 [TabBarState.indicatorPosition]，拖动/弹簧期间不重组、不重排。
 * 页面级左右滑切页由 ③ 层 `TabPager` 承担；手势只接管横向，纵向留给外层滚动。
 *
 * @param tabs 标签名；给了 [content] 时只作语义身份，不参与量宽
 * @param selectedIndex 选中项，越界夹进范围
 * @param onSelect 只在点击或拖动结束时回调
 * @param style 完整栏样式，默认 [TabBarStyle.Pill]
 * @param height 整条栏高度，指示器与内容居中都由它推导
 * @param width 整条栏宽度；不传铺满可用宽，传了固定
 * @param cornerRadius 外轮廓圆角；不传按高度一半（两端半圆），指示器同心内缩
 * @param content 自定义条目内容（图标 + 文字），着色由组件按距离统一处理
 * @param host 使用语义（独立 / 整页滑动宿主）
 */
@Composable
fun TabBar(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    style: TabBarStyle,
    modifier: Modifier = Modifier,
    height: Dp = TabBarDefaults.Height,
    width: Dp = Dp.Unspecified,
    cornerRadius: Dp = Dp.Unspecified,
    content: (@Composable (index: Int) -> Unit)? = null,
    host: TabBarHost = TabBarHost.Standalone,
) {
    if (tabs.isEmpty()) return
    val selected = selectedIndex.coerceIn(0, tabs.lastIndex)
    val paged = host is TabBarHost.Paged
    val state = when (host) {
        TabBarHost.Standalone -> rememberTabBarState(selected)
        is TabBarHost.Paged -> host.state
    }
    val layout: @Composable (Modifier) -> Unit = { layoutModifier ->
        TabBarLayout(
            tabs = tabs,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            style = style,
            modifier = layoutModifier,
            height = height,
            width = width,
            cornerRadius = cornerRadius,
            state = state,
            paged = paged,
            content = content,
        )
    }
    // GlassPill 自带玻璃栏体；其余样式直接落在页面上
    if (style == TabBarStyle.GlassPill) {
        Glass(
            role = GlassRole.Bar,
            shape = RoundedCornerShape(barOuterRadius(height, cornerRadius)),
            modifier = modifier.barBounds(width, height),
        ) {
            layout(Modifier.fillMaxSize())
        }
    } else {
        layout(modifier)
    }
}

/** 栏的尺寸约束：宽度不传铺满，传了固定；高度恒来自 `height` */
private fun Modifier.barBounds(width: Dp, height: Dp): Modifier =
    then(if (width == Dp.Unspecified) Modifier.fillMaxWidth() else Modifier.width(width))
        .height(height)

/** 外轮廓圆角：不传按高度一半（两端半圆）；轨道框、玻璃栏体、胶囊共用这一份 */
private fun barOuterRadius(height: Dp, cornerRadius: Dp): Dp =
    if (cornerRadius == Dp.Unspecified) height / 2 else cornerRadius

/** 栏本体：状态与是否整页滑动由 [TabBar] 显式传入 */
@Composable
private fun TabBarLayout(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    style: TabBarStyle,
    modifier: Modifier = Modifier,
    height: Dp = TabBarDefaults.Height,
    width: Dp = Dp.Unspecified,
    cornerRadius: Dp = Dp.Unspecified,
    state: TabBarState,
    paged: Boolean,
    content: (@Composable (index: Int) -> Unit)? = null,
) {
    val lastIndex = tabs.lastIndex
    val selected = selectedIndex.coerceIn(0, lastIndex)
    // 手势闭包只读首帧捕获值，这两个需单独取最新
    val currentSelected by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)

    val selectionSpec = if (style == TabBarStyle.Underline) UnderlineSpring else SelectionSpring
    LaunchedEffect(selected, style) {
        state.springTo(selected.toFloat(), selectionSpec)
    }

    val textStyle = MaterialTheme.typography.titleSmall
    val scheme = MaterialTheme.colorScheme
    val hairline = Theme.dimension.hairline
    // 强调色从 primaryContainer 往 primary 加深，上限为主色
    val strongColor = lerp(
        scheme.primaryContainer,
        scheme.primary,
        TabBarDefaults.IndicatorDepth.coerceIn(0f, 1f),
    )
    // 指示器色与选中文字色成对决定
    val indicatorColor: Color
    val activeColor: Color
    when (style) {
        TabBarStyle.Pill -> {
            indicatorColor = strongColor
            activeColor = scheme.onPrimary
        }
        TabBarStyle.GlassPill -> {
            indicatorColor = scheme.primaryContainer.copy(alpha = TabBarDefaults.GlassPillAlpha)
            activeColor = scheme.onPrimaryContainer
        }
        TabBarStyle.Underline -> {
            indicatorColor = strongColor
            activeColor = strongColor
        }
    }
    val idleColor = scheme.onSurfaceVariant
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // 纯文字胶囊按实测字宽 + 两侧呼吸；自定义内容不量宽，胶囊铺满整格
    val labelWidths: List<Dp>? = if (style != TabBarStyle.Underline && content == null) {
        remember(tabs, textStyle, density) {
            tabs.map { label ->
                val text = measurer.measure(text = label, style = textStyle, maxLines = 1, softWrap = false)
                with(density) { text.size.width.toDp() } + TabBarDefaults.IndicatorPadding * 2
            }
        }
    } else {
        null
    }

    // 胶囊圆角按外轮廓同心内缩一个 inset
    val outerRadius = barOuterRadius(height, cornerRadius)
    val indicatorRadius = (outerRadius - TabBarDefaults.IndicatorInset)
        .coerceIn(0.dp, (height - TabBarDefaults.IndicatorInset * 2) / 2)

    BoxWithConstraints(
        modifier = modifier.barBounds(width, height),
    ) {
        val cell = maxWidth / tabs.size
        // Pill 的轨道框：卡片同层底色 + 1dp 发丝描边
        if (style == TabBarStyle.Pill) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        val stroke = hairline.toPx()
                        val inset = stroke / 2f
                        val topLeft = Offset(inset, inset)
                        val frameSize = Size(size.width - stroke, size.height - stroke)
                        val radius = CornerRadius((outerRadius.toPx() - inset).coerceAtLeast(0f))
                        drawRoundRect(
                            color = scheme.surfaceContainer,
                            topLeft = topLeft,
                            size = frameSize,
                            cornerRadius = radius,
                        )
                        drawRoundRect(
                            color = scheme.outlineVariant,
                            topLeft = topLeft,
                            size = frameSize,
                            cornerRadius = radius,
                            style = Stroke(width = stroke),
                        )
                    },
            )
        }
        // Underline 底部自带一条灰线：指示条压在它上面滑（先画线、后画指示条）
        if (style == TabBarStyle.Underline) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        val thickness = hairline.toPx().coerceAtLeast(1f)
                        drawRect(
                            color = scheme.outlineVariant,
                            topLeft = Offset(0f, size.height - thickness),
                            size = Size(size.width, thickness),
                        )
                    },
            )
        }
        // 指示器在绘制阶段算几何，动画期间只有这个节点失效
        Box(
            modifier = Modifier
                .matchParentSize()
                .tabIndicator(
                    style = style,
                    position = { state.indicatorPosition },
                    lastIndex = lastIndex,
                    cell = cell,
                    labelWidths = labelWidths,
                    color = indicatorColor,
                    indicatorRadius = indicatorRadius,
                ),
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .selectableGroup()
                .pointerInput(state, tabs.size, paged, style) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val cellWidth = size.width / tabs.size.toFloat()
                        fun indexAt(x: Float) = (x / cellWidth - 0.5f).coerceIn(0f, lastIndex.toFloat())

                        val dragged = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                            change.consume()
                            state.dragTo(indexAt(change.position.x))
                        } ?: return@awaitEachGesture // 没过 slop 视为点击

                        horizontalDrag(dragged.id) { change ->
                            change.consume()
                            state.dragTo(indexAt(change.position.x))
                        }

                        // 落点看指示器位置而非位移：越过半格就换；整页滑动只切相邻标签
                        val target = if (paged) {
                            when {
                                state.indicatorPosition >= currentSelected + 0.5f ->
                                    (currentSelected + 1).coerceAtMost(lastIndex)
                                state.indicatorPosition <= currentSelected - 0.5f ->
                                    (currentSelected - 1).coerceAtLeast(0)
                                else -> currentSelected
                            }
                        } else {
                            state.indicatorPosition.roundToInt().coerceIn(0, lastIndex)
                        }
                        // 先弹向落点再回调选中项，避免选中变化触发的 springTo 重复起跳
                        state.springTo(target.toFloat(), selectionSpec)
                        if (target != currentSelected) select(target)
                    }
                },
        ) {
            tabs.forEachIndexed { index, label ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = index == selected,
                            interactionSource = null,
                            indication = null,
                            role = Role.Tab,
                            onClick = { select(index) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    // 按与指示器的距离在 idle → active 间着色（绘制阶段，不参与组合）
                    Box(
                        modifier = Modifier.tabContentTint(
                            idle = idleColor,
                            active = activeColor,
                            weight = {
                                val p = state.indicatorPosition.coerceIn(0f, lastIndex.toFloat())
                                (1f - abs(index - p)).coerceIn(0f, 1f)
                            },
                        ),
                    ) {
                        if (content == null) {
                            Text(
                                text = label,
                                style = textStyle,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                            )
                        } else {
                            content(index)
                        }
                    }
                }
            }
        }
    }
}

/**
 * 指示器绘制：连续下标定中心，行进中按 `4t(1-t)` 鼓包（胶囊变宽、下划线拉长），落位归零。
 * 只在绘制阶段读位置。
 */
private fun Modifier.tabIndicator(
    style: TabBarStyle,
    position: () -> Float,
    lastIndex: Int,
    cell: Dp,
    labelWidths: List<Dp>?,
    color: Color,
    indicatorRadius: Dp,
): Modifier = drawBehind {
    val p = position().coerceIn(0f, lastIndex.toFloat())
    val cellPx = cell.toPx()
    val center = cellPx * (p + 0.5f)
    val from = floor(p).coerceIn(0f, lastIndex.toFloat()).toInt()
    val to = (from + 1).coerceAtMost(lastIndex)
    val fraction = (p - from).coerceIn(0f, 1f)
    val travel = 4f * fraction * (1f - fraction)
    when (style) {
        TabBarStyle.Pill, TabBarStyle.GlassPill -> {
            val inset = TabBarDefaults.IndicatorInset.toPx()
            fun widthOf(index: Int): Float =
                labelWidths?.get(index)?.toPx() ?: (cellPx - inset * 2).coerceAtLeast(0f)
            val fromWidth = widthOf(from)
            val baseWidth = fromWidth + (widthOf(to) - fromWidth) * fraction
            // 宽度上限取整栏：夹到格子宽会让长标签的胶囊比字还窄
            val width = (baseWidth + cellPx * TabBarDefaults.Stretch * travel)
                .coerceAtMost((size.width - inset * 2).coerceAtLeast(0f))
            val left = (center - width / 2f)
                .coerceIn(inset, (size.width - inset - width).coerceAtLeast(inset))
            drawRoundRect(
                color = color,
                topLeft = Offset(left, inset),
                size = Size(width, size.height - inset * 2),
                cornerRadius = CornerRadius(indicatorRadius.toPx()),
            )
        }

        TabBarStyle.Underline -> {
            val thickness = TabBarDefaults.UnderlineHeight.toPx()
            val baseWidth = minOf(TabBarDefaults.UnderlineWidth.toPx(), cellPx)
            val width = baseWidth + cellPx * TabBarDefaults.UnderlineStretch * travel
            val left = (center - width / 2f)
                .coerceIn(0f, (size.width - width).coerceAtLeast(0f))
            drawRoundRect(
                color = color,
                topLeft = Offset(left, size.height - thickness),
                size = Size(width, thickness),
                cornerRadius = CornerRadius(thickness / 2f),
            )
        }
    }
}

/** 标签内容按与指示器的距离着色：绘制期用离屏图层 `SrcIn`，避免组合期读位置 */
private fun Modifier.tabContentTint(
    idle: Color,
    active: Color,
    weight: () -> Float,
): Modifier = drawWithCache {
    val paint = Paint()
    val bounds = Rect(0f, 0f, size.width, size.height)
    onDrawWithContent {
        paint.colorFilter = ColorFilter.tint(
            color = lerp(idle, active, weight().coerceIn(0f, 1f)),
        )
        drawIntoCanvas { canvas -> canvas.saveLayer(bounds, paint) }
        drawContent()
        drawIntoCanvas { canvas -> canvas.restore() }
    }
}

/**
 * 内容区左右滑动切页修饰符，供 `TabPager` 挂手势，页面不直接用。
 * 拖满一个内容区宽度指示器走一格；松手按甩动速度或是否越过半格决定目标，否则弹回。
 */
fun Modifier.tabSwipe(
    state: TabBarState,
    selectedIndex: Int,
    tabCount: Int,
    onSelect: (Int) -> Unit,
): Modifier = if (tabCount <= 1) {
    this
} else {
    pointerInput(state, selectedIndex, tabCount) {
        val velocityTracker = VelocityTracker()
        awaitEachGesture {
            velocityTracker.resetTracking()
            val lastIndex = (tabCount - 1).coerceAtLeast(0)
            val pageWidth = size.width.coerceAtLeast(1).toFloat()
            val down = awaitFirstDown(requireUnconsumed = false)
            velocityTracker.addPointerInputChange(down)
            val fromIndex = selectedIndex.coerceIn(0, lastIndex)
            val startPosition = state.indicatorPosition
            // 只允许拖向相邻标签
            val minPosition = (fromIndex - 1).coerceAtLeast(0).toFloat()
            val maxPosition = (fromIndex + 1).coerceAtMost(lastIndex).toFloat()
            var x = down.position.x
            var dragDelta = 0f
            fun follow() {
                state.dragTo(
                    (startPosition - dragDelta / pageWidth).coerceIn(minPosition, maxPosition),
                )
            }
            val dragged = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                change.consume()
                velocityTracker.addPointerInputChange(change)
                dragDelta += change.position.x - x
                x = change.position.x
                follow()
            } ?: return@awaitEachGesture
            follow()
            horizontalDrag(dragged.id) { change ->
                change.consume()
                velocityTracker.addPointerInputChange(change)
                dragDelta += change.position.x - x
                x = change.position.x
                follow()
            }
            val flingThresholdPx = TabBarDefaults.SwipeFlingVelocity.toPx()
            val velocityX = velocityTracker.calculateVelocity().x
            val target = when {
                velocityX <= -flingThresholdPx -> (fromIndex + 1).coerceAtMost(lastIndex)
                velocityX >= flingThresholdPx -> (fromIndex - 1).coerceAtLeast(0)
                state.indicatorPosition >= fromIndex + 0.5f -> (fromIndex + 1).coerceAtMost(lastIndex)
                state.indicatorPosition <= fromIndex - 0.5f -> (fromIndex - 1).coerceAtLeast(0)
                else -> fromIndex
            }
            state.springTo(target.toFloat())
            if (target != fromIndex) onSelect(target)
        }
    }
}
