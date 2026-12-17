package com.liomix.mikomi.core.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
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

/**
 * 标签栏：一条胶囊在标签之间滑，按住拖动时胶囊跟着手指走，松手吸附到最近的一个。
 *
 * 复刻 Telegram 资料页「动态 / 已归档的动态」那条的观感：条目高 48、文字两侧各 16、
 * 选中**只换颜色不换字重**。不换字重是刻意的 —— 字重一变文字宽度就变，
 * 胶囊得跟着改尺寸，看起来像在抖。
 *
 * 颜色也不自己挑：胶囊用 `primaryContainer`，内容用它天生的语义配对 `onPrimaryContainer`
 * （浅色 #CDF6E3 ↔ #00623A 约 6.4:1，深色 #00442D ↔ #9EEBC9 约 8:1）。所以
 * 「胶囊上的图标与文字一定比胶囊更深（深色下更亮）」是色板保证的，组件里没有第二处色值。
 *
 * ## 胶囊包住「它知道尺寸的东西」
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
 * 手势里的 `awaitPointerEventScope` 是**受限挂起作用域**，不能调 `Animatable.snapTo`
 * 这类任意挂起函数。所以拖动期间不去碰动画值：只写 [fingerPosition]（指尖的连续下标），
 * 画面优先读它；松手时再一次性把动画器对齐到指尖、清掉覆盖值、弹到落点。
 * 覆盖值一清，画面读到的正好是刚对齐的位置，不会闪。
 *
 * 胶囊中心直接取手指横坐标 —— 跟手就是跟手，中间不再插值，否则拖起来有橡皮筋延迟。
 *
 * 不加自己的水波纹：胶囊的移动本身就是反馈，格子上再叠一层会在半屏范围里闪一下，反而脏。
 *
 * @param tabs 标签名。给了 [content] 时它仍然是这一项的语义身份，只是不再参与量宽
 * @param selectedIndex 选中项，越界会被夹进范围；它变了胶囊才动
 * @param onSelect 只在点击或拖动结束时回调。拖动过程中不回调，否则会被拖着一页页翻
 * @param height 整条栏的高度。胶囊高、条目内容的居中都由它推出来 —— 栏高只有这一个来源，
 *   不另外给一个胶囊高（给了就会出现「栏 60、内容按 48 居中」这种半截错位）
 * @param cornerRadius 外层容器（TabBar 背后的胶囊/圆角卡片）的圆角半径。指示器圆角按
 *   `容器圆角 - IndicatorInset` 同心收一档，四边和四角的间距才都是同一个 inset；
 *   不传按整条栏的胶囊处理（`height / 2`），此时等价于两端半圆
 * @param content 自定义条目内容。颜色由外部经 `LocalContentColor` 注入，图标与文字都会跟着胶囊变色
 */
@Composable
fun TabBar(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = TabBarDefaults.Height,
    cornerRadius: Dp = Dp.Unspecified,
    content: (@Composable (index: Int) -> Unit)? = null,
) {
    if (tabs.isEmpty()) return

    val lastIndex = tabs.lastIndex
    val selected = selectedIndex.coerceIn(0, lastIndex)
    // 连续下标：1.5 表示「正从第 1 个走向第 2 个，走了一半」。位移、宽度、文字配色全由它推出来
    val position = remember { Animatable(selected.toFloat()) }
    // 拖动期间的覆盖值，null = 没在拖。它只活在手指按下的这段时间里
    var fingerPosition by remember { mutableStateOf<Float?>(null) }
    val scope = rememberCoroutineScope()
    // 手势块活在 pointerInput 里、key 不含这两个值，读到的一直是首帧那份，得单独取最新
    val currentSelected by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)

    LaunchedEffect(selected) {
        position.animateTo(selected.toFloat(), SelectionSpring)
    }

    val style = MaterialTheme.typography.titleSmall
    // 胶囊底色与它的内容色是语义配对，深浅由色板负责（浅色 0.94 ↔ 0.42，深色 0.34 ↔ 0.88），
    // 组件只负责在「灰 → 深色」之间按距离插值，不自己挑色，也不写死某个深度
    val pillColor = MaterialTheme.colorScheme.primaryContainer
    val idleColor = MaterialTheme.colorScheme.onSurfaceVariant
    val activeColor = MaterialTheme.colorScheme.onPrimaryContainer
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // 只有纯文字模式需要量宽：量出来的必须和下面真正 Text 的排版一致（同 style、单行、不换行）。
    // 胶囊 = 文字宽 + 两侧呼吸，呼吸宽度与 Telegram 的条目内边距同档
    val labelWidths = if (content == null) {
        remember(tabs, style, density) {
            tabs.map { label ->
                val text = measurer.measure(text = label, style = style, maxLines = 1, softWrap = false)
                with(density) { text.size.width.toDp() } + TabBarDefaults.IndicatorPadding * 2
            }
        }
    } else {
        emptyList()
    }

    // 栏高只有一个来源：胶囊高、内容居中全由 [height] 推出来。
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
        // 有自定义内容时不知道内容多宽，胶囊就铺满整格、四面等距；纯文字时贴着文字
        val pillWidth = { index: Int ->
            if (content == null) labelWidths[index] else (cell - inset * 2).coerceAtLeast(0.dp)
        }

        val p = (fingerPosition ?: position.value).coerceIn(0f, lastIndex.toFloat())
        val from = floor(p).toInt().coerceIn(0, lastIndex)
        val to = (from + 1).coerceAtMost(lastIndex)
        val t = (p - from).coerceIn(0f, 1f)

        // 格子等宽，所以「胶囊中心」就是手指的横坐标：p 换算回格子中心，正好差半格
        val center = cell * (p + 0.5f)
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

        Row(
            modifier = Modifier
                .fillMaxSize()
                .selectableGroup()
                .pointerInput(tabs.size) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // size 取的是这个 Row 的布局尺寸；格子等宽，一格就是 1/count
                        val cellWidth = size.width / tabs.size.toFloat()
                        // 手指落在第 i 格 → 胶囊中心也到第 i 格中心，两次坐标系正好差半格
                        fun indexAt(x: Float) = (x / cellWidth - 0.5f).coerceIn(0f, lastIndex.toFloat())

                        var x = down.position.x
                        val dragged = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                            change.consume()
                            x = change.position.x
                        } ?: return@awaitEachGesture // 没过 slop：是点击，交回标签
                        fingerPosition = indexAt(x)

                        horizontalDrag(dragged.id) { change ->
                            change.consume()
                            x = change.position.x
                            fingerPosition = indexAt(x)
                        }

                        val releasedAt = fingerPosition ?: position.value
                        val nearest = releasedAt.roundToInt().coerceIn(0, lastIndex)
                        if (nearest != currentSelected) select(nearest)
                        scope.launch {
                            // 指哪儿松手就从哪儿起跳 —— 先把动画器对齐到指尖，不这么做会从上一个标签弹
                            position.snapTo(releasedAt)
                            fingerPosition = null
                            position.animateTo(nearest.toFloat(), SelectionSpring)
                        }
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
                                style = style,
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
