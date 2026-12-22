package com.liomix.mikomi.core.component

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 尺寸与手感系数。和 [ProgressBarDefaults] 一样只放「差一档就表达不了」的区别。 */
object TabBarDefaults {
    /** 只有文字时的高度：触控区下限，也是 Telegram 资料页那排标签的高度 */
    val Height = 48.dp

    /**
     * 胶囊到栏边界的距离，四面同一个数 —— 「等距」只有这一个来源。
     * 竖向永远用它；横向只在给了 [TabBar] 的 `content` 时用它（纯文字时横向由文字宽度决定）。
     */
    val IndicatorInset = 6.dp

    /** 纯文字时胶囊在文字两侧各撑出去的量：与 Telegram 条目的左右内边距同档 */
    val IndicatorPadding = 16.dp

    /** 途中胶囊最多多胖出 0.35 个格宽 —— 就是「液体」那一下 */
    const val Stretch = 0.35f

    /** 左右滑动松手时的快甩速度阈值：超过它按甩动方向切到相邻标签，否则看胶囊是否越过半格 */
    val SwipeFlingVelocity = 400.dp

    /**
     * 选中胶囊的底色透明度。
     *
     * 底栏是压在内容上的磨砂玻璃：胶囊若用不透明底色，选中那一格会把背后的模糊直接截断，
     * 整条栏看起来就只剩旁边能糊。带透明度后它只是玻璃上多叠一层染色，
     * 背后仍是同一块连续模糊的玻璃；0.75 在「染色够明显」与「不挡死模糊」之间取深一点的平衡。
     */
    const val PillAlpha = 0.75f

    /** 下划线样式的指示条宽度与高度：短线居中压在选中标签正下方 */
    val UnderlineWidth = 24.dp
    val UnderlineHeight = 2.dp
}

/**
 * 标签栏的视觉语义：由调用方按「这条栏在页面里是什么角色」显式选择，不在组件里猜。
 *
 * - [Pill]：半透明胶囊跟着选中项滑动，适合浮层、玻璃容器内的栏目（个人页、底栏）；
 * - [Underline]：无容器、无胶囊，只在选中标签下方画一条短线，适合页面结构导航
 *   （详情页头部与内容之间的标签栏）。
 */
enum class TabBarStyle {
    Pill,
    Underline,
}

/**
 * 胶囊的落位动画。用弹簧而不是 `Motion` 里的时长令牌：拖动结束那一刻胶囊是有速度的，
 * 弹簧才接得住这点惯性，缓动曲线做不到。阻尼 0.7 留约 5% 回弹 ——
 * 刚好够看出它是软的，再多就像弹球了。
 */
private val SelectionSpring: SpringSpec<Float> = spring(
    dampingRatio = 0.7f,
    // Low 比 MediumLow 更慢：标签切换时胶囊拖得更长一点，仍保持同样的 5% 回弹比例
    stiffness = Spring.StiffnessLow,
)

/** 下划线落位不要回弹：一条短线的职责是准确指向选中项，带过冲会显得在抖 */
private val UnderlineSpring: SpringSpec<Float> = spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow,
)

/**
 * 标签栏里胶囊的连续位置：**只在内容区左右滑动跟手时需要在外面握住它**。
 *
 * 拖动中由 [dragTo] 直接写位置（指尖到哪胶囊到哪，没有待定值也没有逐帧快照）；
 * 松手、点击、外部改选中项都只调 [springTo]，起点永远是当前位置 [position]，
 * 所以拖动松手不会先弹回原标签再跳过去。选中项本身仍由调用方控制，
 * 底栏这类不滑内容的场景不用碰这个类。
 */
@Stable
class TabBarState internal constructor(
    initialIndex: Int,
    private val scope: CoroutineScope,
) {
    /** 胶囊的连续下标：拖动时等于指尖，松手后由弹簧动画接管 */
    var position by mutableFloatStateOf(initialIndex.toFloat())
        private set

    private var animation: Job? = null
    private var animationTarget: Float? = null

    /** 拖动中：把胶囊直接对齐到连续下标 [value]（跟手，不经过弹簧） */
    internal fun dragTo(value: Float) {
        animation?.cancel()
        animationTarget = null
        position = value
    }

    /** 弹到 [target]：从当前 [position] 起跳，拖动松手与点击都不跳 */
    internal fun springTo(
        target: Float,
        animationSpec: SpringSpec<Float> = SelectionSpring,
    ) {
        if (animation?.isActive == true && animationTarget == target) return
        animation?.cancel()
        animationTarget = target
        animation = scope.launch {
            animate(
                initialValue = position,
                targetValue = target,
                animationSpec = animationSpec,
            ) { value, _ -> position = value }
        }
    }
}

/**
 * 创建 [TabBarState]；一般不用手动调 —— [TabBar] 默认在内部建一份，
 * 只有内容区还要用 `Modifier.tabSwipe` 驱动同一个胶囊时才需要提到页面里共用。
 */
@Composable
fun rememberTabBarState(initialIndex: Int = 0): TabBarState {
    val scope = rememberCoroutineScope()
    return remember { TabBarState(initialIndex, scope) }
}

/**
 * 标签栏：指示器在标签之间滑动，按住拖动时跟着手指走，松手吸附到最近的一个。
 *
 * 两种视觉语义由 [style] 显式选择，手势、选中语义与连续位置状态只有这一套：
 * - [TabBarStyle.Pill]：一条半透明胶囊，复刻 Telegram 资料页观感（高 48、文字两侧各 16、
 *   选中**只换颜色不换字重**，避免胶囊跟着字宽抖）；
 * - [TabBarStyle.Underline]：无容器无胶囊，文字下方一条短圆角横线，配色直接取
 *   `onSurfaceVariant → primary`，不起回弹弹簧，适合详情页那种页面结构导航。
 *
 * ## 胶囊（[TabBarStyle.Pill]）包住「它知道尺寸的东西」
 *
 * - **只给文字**（默认）：文字宽是量得出来的，胶囊就贴着文字 —— 长短不一的标签拿到宽窄不同的
 *   胶囊，走过去的过程中宽度跟着插值变胖变瘦。铺满格子的话就退化成 segmented control 了。
 * - **给了 [content]**（图标 + 文字这类竖排内容）：内容有多宽只有调用方知道，胶囊不去猜，
 *   改成铺满整格、四面留 [TabBarDefaults.IndicatorInset] 的等距。猜错的代价是一圈露在胶囊外的边。
 *
 * 两种情况都叠一个 `4t(1-t)` 的鼓包：两端恒为 0（落位时一定回到标准宽），中点最胖。
 * 「液体」全靠宽度插值 + 鼓包这两件事，没有第二套动画。
 *
 * ## 手势
 * 越过 touch slop 才算拖动，没越过就是点击 —— 点击仍归各标签自己的 `selectable`。
 * 用 `awaitHorizontalTouchSlopOrCancellation` 而不是 `detectHorizontalDragGestures`：
 * 前者只在横向越过阈值时接管，纵向滑动照旧留给外面的滚动容器；后者拿不到起手坐标。
 *
 * 手势里的 `awaitPointerEventScope` 是**受限挂起作用域**，不能调任意挂起函数。
 * 所以拖动期间只写 [TabBarState.dragTo]（直接改进度状态），松手后再调一次
 * [TabBarState.springTo]：起点就是当前位置，不会先弹回原标签再走。
 *
 * 胶囊中心直接取手指横坐标 —— 跟手就是跟手，中间不再插值，否则拖起来有橡皮筋延迟。
 *
 * 不加自己的水波纹：胶囊的移动本身就是反馈，格子上再叠一层会在半屏范围里闪一下，反而脏。
 *
 * @param tabs 标签名。给了 [content] 时它仍然是这一项的语义身份，只是不再参与量宽
 * @param selectedIndex 选中项，越界会被夹进范围；它变了指示器才动
 * @param onSelect 只在点击或拖动结束时回调。拖动过程中不回调，否则会被拖着一页页翻
 * @param style 视觉语义：胶囊（浮层/玻璃内）或底部短线（页面结构导航）
 * @param height 整条栏的高度。指示器尺寸、条目内容的居中都由它推出来 —— 栏高只有这一个来源，
 *   不另外给一个指示器高（给了就会出现「栏 60、内容按 48 居中」这种半截错位）
 * @param cornerRadius 外层容器（TabBar 背后的胶囊/圆角卡片）的圆角半径，仅 [TabBarStyle.Pill] 生效。
 *   指示器圆角按 `容器圆角 - IndicatorInset` 同心收一档，四边和四角的间距才都是同一个 inset；
 *   不传按整条栏的胶囊处理（`height / 2`），此时等价于两端半圆
 * @param swipeEnabled 是否开启「左右滑动切到相邻标签」：横向拖动时指示器跟手，松手看指示器是否越过半格
 *   （或甩动够快）决定切到前/后一个标签；不开启时按原行为拖到哪格松手选哪格。默认关闭，避免底栏等场景被误触
 * @param state 指示器位置的共享状态；默认在内部新建。只有内容区也要用 `Modifier.tabSwipe`
 *   把指示器一起拖着走时，才由页面传入同一份
 * @param content 自定义条目内容。颜色由外部经 `LocalContentColor` 注入，图标与文字都会跟着指示器变色
 */
@Composable
fun TabBar(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    style: TabBarStyle,
    modifier: Modifier = Modifier,
    height: Dp = TabBarDefaults.Height,
    cornerRadius: Dp = Dp.Unspecified,
    swipeEnabled: Boolean = false,
    state: TabBarState = rememberTabBarState(selectedIndex),
    content: (@Composable (index: Int) -> Unit)? = null,
) {
    if (tabs.isEmpty()) return

    val lastIndex = tabs.lastIndex
    val selected = selectedIndex.coerceIn(0, lastIndex)
    // 手势块活在 pointerInput 里、key 不含这两个值，读到的一直是首帧那份，得单独取最新
    val currentSelected by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)

    val selectionSpec = if (style == TabBarStyle.Underline) UnderlineSpring else SelectionSpring

    LaunchedEffect(selected, style) {
        state.springTo(selected.toFloat(), selectionSpec)
    }

    val textStyle = MaterialTheme.typography.titleSmall
    val scheme = MaterialTheme.colorScheme
    // 胶囊底色与它的内容色是语义配对，深浅由色板负责（浅色 0.94 ↔ 0.42，深色 0.34 ↔ 0.88），
    // 组件只负责在「灰 → 深色」之间按距离插值，不自己挑色，也不写死某个深度。
    // 底色带透明度：叠在半透明玻璃上时它只是叠一层染色，不能变成不透明块把背后的模糊挡掉
    val pillColor = scheme.primaryContainer.copy(alpha = TabBarDefaults.PillAlpha)
    val idleColor = scheme.onSurfaceVariant
    // 胶囊里的字用 onPrimaryContainer；下划线样式没有底色，选中字直接用品牌主色
    val activeColor = when (style) {
        TabBarStyle.Pill -> scheme.onPrimaryContainer
        TabBarStyle.Underline -> scheme.primary
    }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // 只有胶囊 + 纯文字模式需要量宽：量出来的必须和下面真正 Text 的排版一致（同 style、单行、不换行）。
    // 胶囊 = 文字宽 + 两侧呼吸，呼吸宽度与 Telegram 的条目内边距同档
    val labelWidths = if (style == TabBarStyle.Pill && content == null) {
        remember(tabs, textStyle, density) {
            tabs.map { label ->
                val text = measurer.measure(text = label, style = textStyle, maxLines = 1, softWrap = false)
                with(density) { text.size.width.toDp() } + TabBarDefaults.IndicatorPadding * 2
            }
        }
    } else {
        emptyList()
    }

    // 栏高只有一个来源：指示器尺寸、内容居中全由 [height] 推出来。
    // 曾经这里写死成默认值，于是出现「栏 60、内容按 48 居中、胶囊从 48 处被裁掉一刀」三种症状
    val inset = TabBarDefaults.IndicatorInset
    val pillHeight = height - inset * 2
    // 同心圆角：外层圆角向内收一个 inset 才和容器四边等距。
    // 外层是整圆胶囊（半径 = height/2）时，内缩后正好等于 pillHeight/2，即原来的两端半圆。
    val outerRadius = if (cornerRadius == Dp.Unspecified) height / 2 else cornerRadius
    val indicatorRadius = (outerRadius - inset).coerceIn(0.dp, pillHeight / 2)
    val indicatorShape = RoundedCornerShape(indicatorRadius)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
    ) {
        val cell = maxWidth / tabs.size
        val p = state.position.coerceIn(0f, lastIndex.toFloat())
        // 格子等宽，所以「指示器中心」就是手指的横坐标：p 换算回格子中心，正好差半格
        val center = cell * (p + 0.5f)

        if (style == TabBarStyle.Pill) {
            // 有自定义内容时不知道内容多宽，胶囊就铺满整格、四面等距；纯文字时贴着文字
            val pillWidth = { index: Int ->
                if (content == null) labelWidths[index] else (cell - inset * 2).coerceAtLeast(0.dp)
            }
            val from = floor(p).toInt().coerceIn(0, lastIndex)
            val to = (from + 1).coerceAtMost(lastIndex)
            val t = (p - from).coerceIn(0f, 1f)
            val baseWidth = pillWidth(from) * (1f - t) + pillWidth(to) * t
            val bulge = TabBarDefaults.Stretch * 4f * t * (1f - t)
            // 胶囊活在「内缩一圈之后」的坐标系里：宽不超过栏宽减两圈，左边缘也不许越过那一圈。
            // 「离边框等距」是 TabBar 自己的默认规则，不靠调用方传，也传不了。
            // 上限取整栏而不是格子：夹到格子宽会让长标签的胶囊比文字还窄，看起来像被截断；
            // 压到邻居身上无所谓，文字本来就画在胶囊上面
            val width = (baseWidth + cell * bulge).coerceAtMost((maxWidth - inset * 2).coerceAtLeast(0.dp))
            val left = (center - width * 0.5f)
                .coerceIn(inset, (maxWidth - inset - width).coerceAtLeast(inset))

            Box(
                modifier = Modifier
                    .offset(x = left, y = inset)
                    .size(width = width, height = pillHeight)
                    .background(pillColor, indicatorShape),
            )
        } else {
            // 下划线：固定短横线，随连续位置平移，不随标签文字变宽变窄
            val underlineWidth = minOf(TabBarDefaults.UnderlineWidth, cell)
            val left = (center - underlineWidth * 0.5f)
                .coerceIn(0.dp, (maxWidth - underlineWidth).coerceAtLeast(0.dp))
            Box(
                modifier = Modifier
                    .offset(x = left, y = height - TabBarDefaults.UnderlineHeight)
                    .size(width = underlineWidth, height = TabBarDefaults.UnderlineHeight)
                    .background(activeColor, CircleShape),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .selectableGroup()
                .pointerInput(state, tabs.size, swipeEnabled, style) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // size 取的是这个 Row 的布局尺寸；格子等宽，一格就是 1/count
                        val cellWidth = size.width / tabs.size.toFloat()
                        // 手指落在第 i 格 → 胶囊中心也到第 i 格中心，两次坐标系正好差半格
                        fun indexAt(x: Float) = (x / cellWidth - 0.5f).coerceIn(0f, lastIndex.toFloat())

                        val dragged = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                            change.consume()
                            state.dragTo(indexAt(change.position.x))
                        } ?: return@awaitEachGesture // 没过 slop：是点击，交回标签

                        horizontalDrag(dragged.id) { change ->
                            change.consume()
                            state.dragTo(indexAt(change.position.x))
                        }

                        // 落点看胶囊此刻的位置：越过半格就换过去，跟手指走多少无关；
                        // 只按位移阈值判的话胶囊已经 60% 压在下一个标签上仍会被弹回
                        val target = if (swipeEnabled) {
                            when {
                                state.position >= currentSelected + 0.5f ->
                                    (currentSelected + 1).coerceAtMost(lastIndex)
                                state.position <= currentSelected - 0.5f ->
                                    (currentSelected - 1).coerceAtLeast(0)
                                else -> currentSelected
                            }
                        } else {
                            state.position.roundToInt().coerceIn(0, lastIndex)
                        }
                        // 先从指尖弹向落点，再通知选中项：选中项变化触发的 springTo 看到目标一致会直接跳过
                        state.springTo(target.toFloat(), selectionSpec)
                        if (target != currentSelected) select(target)
                    }
                },
        ) {
            tabs.forEachIndexed { index, label ->
                // 0 = 完全不是当前项，1 = 正好选中。夹在中间时两个标签各占一半色，
                // 与「胶囊同时压着两个」的画面一致
                val weight = (1f - abs(index - p)).coerceIn(0f, 1f)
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
                    // 用 ContentColor 而不是把颜色当参数传下去：图标与文字默认都吃这个值，
                    // 自定义内容里一个字都不用接线就跟着胶囊变色
                    CompositionLocalProvider(
                        LocalContentColor provides lerp(
                            start = idleColor,
                            stop = activeColor,
                            fraction = weight,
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
 * 给标签内容区用的「左右滑动切标签」修饰符：左滑下一个、右滑上一个，默认关闭。
 *
 * 跟手比例照翻页的直觉来：**拖满一整个内容区宽度，胶囊才走完一格**。按固定位移
 * （如 72dp）算比例会让小半下就扫过整条栏，看起来像瞬移；按内容宽算，胶囊始终
 * 以拖动内容同样的缓急移动。松手时：
 * - 甩得够快（越过 [TabBarDefaults.SwipeFlingVelocity]）按甩动方向切到相邻标签；
 * - 否则胶囊已经越过半格就切过去，没到半格弹回原位。
 *
 * 与 [TabBar] 共用同一份 [state]，内容区和标签栏动的是同一个胶囊。
 * 手势挂在内容区而不是 TabBar 内：TabBar 只占那一条栏，用户在卡片/内容区左右滑也要能切。
 */
fun Modifier.tabSwipe(
    state: TabBarState,
    selectedIndex: Int,
    tabCount: Int,
    onSelect: (Int) -> Unit,
    enabled: Boolean = false,
): Modifier = if (!enabled || tabCount <= 1) {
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
            val startPosition = state.position
            // 只允许拖向相邻标签：多拖的部分停在邻居上，不会越过一格
            val minPosition = (fromIndex - 1).coerceAtLeast(0).toFloat()
            val maxPosition = (fromIndex + 1).coerceAtMost(lastIndex).toFloat()
            var x = down.position.x
            var dragDelta = 0f
            fun follow() {
                state.dragTo(
                    (startPosition - dragDelta / pageWidth).coerceIn(minPosition, maxPosition),
                )
            }
            // 和 TabBar 同一条手势链：横向越过 slop 才接管，纵向留给外层滚动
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
                state.position >= fromIndex + 0.5f -> (fromIndex + 1).coerceAtMost(lastIndex)
                state.position <= fromIndex - 0.5f -> (fromIndex - 1).coerceAtLeast(0)
                else -> fromIndex
            }
            state.springTo(target.toFloat())
            if (target != fromIndex) onSelect(target)
        }
    }
}
