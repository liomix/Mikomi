package com.liomix.mikomi.core.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.theme.Theme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** 底部抽屉的固定规格：吸附档位、阻尼、关闭阈值与外形，不另立主题令牌 */
object BottomDrawerDefaults {
    /**
     * 默认两档吸附，取父容器高度的比例：
     * - 首档 60%：打开时停在这里；
     * - 末档 80%：向上拖能到的最高档，同时是继续上拉时开始加阻尼的上限。
     */
    val Detents: List<Float> = listOf(0.6f, 0.8f)

    /** 遮罩浓度：把背后页面压暗一档，够分清前后又不至于黑成一片 */
    const val ScrimAlpha = 0.32f

    /** 超过最高档继续上拉时的阻尼系数：拉 4px 只再多露出 1px */
    const val DampingResistance = 0.25f

    /** 阻尼最多允许多露出的高度（父容器比例）：橡皮筋有底，不会把抽屉拉满屏 */
    const val MaxOvershootFraction = 0.06f

    /** 慢放松手时低于最低档的这个比例就关闭，否则就近弹回最低档 */
    const val DismissFraction = 0.5f

    /** 甩动关闭 / 换档的速度阈值（dp/s）：超过它按方向换档，不看当前离哪一档更近 */
    val FlingVelocity: Dp = 600.dp

    /** 与 `shapes.extraLarge` 同一档（24dp）：只圆上沿，底部贴屏幕底边 */
    val Shape: Shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

    /** 宽屏（平板 / 横屏）上的最大宽度：再宽就不是抽屉而是一整页了 */
    val MaxWidth = 640.dp

    /** 顶部拖动指示条尺寸：只做「这里可以拖」的视觉提示，命中区是整个面板 */
    val HandleWidth = 36.dp
    val HandleHeight = 4.dp
}

/** 档位比较的容差：浮点比例比较不写等号，避免 0.6 算成 0.59999998 时判错方向 */
private const val SnapEpsilon = 0.005f

/**
 * 底部抽屉：从底边升起、可拖拽的模态浮层。带压暗遮罩，支持点击遮罩、返回键、下拉关闭。
 *
 * ## 状态与位置
 * 受控组件：[visible] 由调用方持有，关闭意图通过 [onDismissRequest] 回传，抽屉自己不藏状态。
 * 它是**覆盖层**：放在页面根 `Box` 的最上层，与页面内容并列，不参与页面排版
 * （父容器需要铺满屏幕，否则遮罩只能盖住父容器那一块）。
 *
 * ```kotlin
 * Box(Modifier.fillMaxSize()) {
 *     PageContent()
 *     BottomDrawer(visible = drawerVisible, onDismissRequest = { drawerVisible = false }) {
 *         // 抽屉内容：已经是缩进过的，不要再加一圈横向 padding
 *     }
 * }
 * ```
 *
 * ## 分档吸附与手势
 * 高度按父容器比例分档（默认 [BottomDrawerDefaults.Detents]：60% 停靠、最高 80%）。
 * 在面板上纵向拖动时高度 1:1 跟手；拖过最高档后继续上拉按 [BottomDrawerDefaults.DampingResistance]
 * 做阻尼（最多再多露 [BottomDrawerDefaults.MaxOvershootFraction]），松手回弹到档位。
 * 松手时：
 * - 甩动速度足够大：按方向落到相邻一档（向下甩已在最低档则关闭）；
 * - 慢放：取最近的一档；已低过最低档一半（[BottomDrawerDefaults.DismissFraction]）则关闭；
 * - 被内容自身的滚动 / 横向滑动消费掉的手势不会抢给抽屉。
 *
 * 面板内的可滚动内容（`LazyColumn`、`verticalScroll`）优先消费自己的手势，
 * 顶部指示条与空白区域始终可以拖动抽屉。
 *
 * ## 动效
 * 面板高度用单一时钟（[Animatable]）驱动：入场从 0 展开到首档，退场收回 0 后卸载，
 * 时长与曲线取 `Theme.motion.standardMs` + `enterEasing`；遮罩透明度跟随同一进度，
 * 所以拖到一半时遮罩已经同步变淡，不会出现「面板走了遮罩还黑着」。
 * 高度变化走布局阶段（自写 layout 修饰符），拖动时不重组内容。
 *
 * ## 材质与安全区
 * 面板是哑光实底（`surfaceContainerLow`），不跟卡片 / 栏的透明度设置走 ——
 * 抽屉里常有列表与长文字，可读性优先；它浮在遮罩上，靠遮罩与圆角交代高度差，不画投影。
 * 面板底色铺到屏幕底边，内容按 `navigationBars` 内缩让位，手势条不会压住内容。
 *
 * ## 返回键
 * 只在可见时注册返回键处理（后注册者优先，确保盖过宿主与导航的返回处理），
 * 隐藏时立即注销；页面不需要再为它另写 `BackHandler`。
 *
 * @param visible 是否显示
 * @param onDismissRequest 点遮罩、按返回键或手势关闭时回调；由调用方把 [visible] 置 false
 * @param modifier 追加在最外层覆盖容器上
 * @param detents 吸附高度档位（父容器比例，0 < x ≤ 1，升序）；首档是打开时的默认高度，末档是上限
 * @param contentPadding 面板给内容的内边距；内容贴边（通栏列表）时传 `PaddingValues()`
 * @param content 抽屉内容；高度等于当前档位，内容超过时自行滚动
 */
@Composable
fun BottomDrawer(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    detents: List<Float> = BottomDrawerDefaults.Detents,
    contentPadding: PaddingValues = PaddingValues(
        start = Theme.spacing.lg,
        end = Theme.spacing.lg,
        top = Theme.spacing.md,
        bottom = Theme.spacing.lg,
    ),
    content: @Composable ColumnScope.() -> Unit,
) {
    val fractions = remember(detents) {
        require(detents.isNotEmpty()) { "底部抽屉至少需要一档吸附高度" }
        require(detents.all { it > 0f && it <= 1f }) { "吸附高度必须在 (0, 1] 之间：$detents" }
        detents.sorted()
    }
    val motion = Theme.motion
    val settleSpec = tween<Float>(
        durationMillis = motion.standardMs,
        easing = motion.enterEasing,
    )
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    // 高度的唯一事实源：0 = 收起，档位 = 当前显示高度（相对父容器）
    val heightFraction = remember { Animatable(0f) }
    // 退场动画结束前仍留在组合里；visible 变 false 后等高度收回 0 再卸载
    var mounted by remember { mutableStateOf(visible) }

    // 返回键只在可见时注册：后注册者优先，进组合越晚越能压过宿主与导航的处理
    if (visible) {
        BackHandler(onBack = onDismissRequest)
    }

    LaunchedEffect(visible) {
        if (visible) {
            mounted = true
            heightFraction.animateTo(fractions.first(), settleSpec)
        } else if (mounted) {
            heightFraction.animateTo(0f, settleSpec)
            mounted = false
        }
    }

    if (!visible && !mounted) return

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
    ) {
        val containerPx = constraints.maxHeight.toFloat()
        // 手势期间手指累计的原始高度（未阻尼）：松手判定按它算，避免异步 snapTo 读到旧值
        var dragRawPx by remember { mutableFloatStateOf(0f) }
        val maxRawFraction = fractions.last() +
            BottomDrawerDefaults.MaxOvershootFraction / BottomDrawerDefaults.DampingResistance
        val dragState = rememberDraggableState { delta ->
            // 向上拖 delta < 0 → 高度增加；向下拖反之
            dragRawPx = (dragRawPx - delta).coerceIn(0f, containerPx * maxRawFraction)
            val target = dampedFraction(dragRawPx / containerPx, fractions)
            scope.launch { heightFraction.snapTo(target) }
        }

        // 遮罩：透明度跟随高度进度，拖动 / 进出场时与面板同步变淡
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = (heightFraction.value / fractions.first()).coerceIn(0f, 1f)
                }
                .background(
                    MaterialTheme.colorScheme.scrim.copy(alpha = BottomDrawerDefaults.ScrimAlpha),
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "关闭",
                    onClick = onDismissRequest,
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = BottomDrawerDefaults.MaxWidth)
                .fillMaxWidth()
                .drawerHeight { heightFraction.value }
                .clip(BottomDrawerDefaults.Shape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .draggable(
                    state = dragState,
                    orientation = Orientation.Vertical,
                    // 退场期间不再接受拖动，避免打断收回动画后停留在半空
                    enabled = visible,
                    onDragStarted = {
                        dragRawPx = heightFraction.value * containerPx
                    },
                    onDragStopped = { velocity ->
                        val flingPx = with(density) { BottomDrawerDefaults.FlingVelocity.toPx() }
                        val current = dampedFraction(dragRawPx / containerPx, fractions)
                        val target = resolveDetent(
                            current = current,
                            velocity = velocity,
                            flingPx = flingPx,
                            detents = fractions,
                        )
                        // 排队在最后一条 snapTo 之后执行：直接 animateTo 会被还没跑的 snapTo 打断
                        scope.launch {
                            if (target == null) {
                                onDismissRequest()
                            } else {
                                heightFraction.animateTo(target, settleSpec)
                            }
                        }
                    },
                ),
        ) {
            BottomDrawerHandle()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(contentPadding),
                content = content,
            )
        }
    }
}

/** 顶部拖动指示条：一条小圆角横杠，提示「这里可以拖」，命中区是整个面板 */
@Composable
private fun BottomDrawerHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = Theme.spacing.sm, bottom = Theme.spacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(BottomDrawerDefaults.HandleWidth)
                .height(BottomDrawerDefaults.HandleHeight)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
    }
}

/**
 * 抽屉高度 = 父容器高度 × 当前比例。放在布局阶段读取比例：
 * 拖动时只触发布局，不触发整个抽屉重组。
 */
private fun Modifier.drawerHeight(fraction: () -> Float): Modifier = layout { measurable, constraints ->
    val height = (constraints.maxHeight * fraction().coerceAtLeast(0f))
        .roundToInt()
        .coerceIn(0, constraints.maxHeight)
    val placeable = measurable.measure(
        constraints.copy(minHeight = height, maxHeight = height),
    )
    layout(placeable.width, height) {
        placeable.place(0, 0)
    }
}

/**
 * 原始高度比例 → 显示高度比例：超过最高档的部分按阻尼递减并封顶，
 * 其余区间 1:1 跟手。
 */
private fun dampedFraction(
    rawFraction: Float,
    detents: List<Float>,
): Float {
    val max = detents.last()
    if (rawFraction <= max) return rawFraction.coerceAtLeast(0f)
    val overshoot = (rawFraction - max) * BottomDrawerDefaults.DampingResistance
    return max + minOf(overshoot, BottomDrawerDefaults.MaxOvershootFraction)
}

/**
 * 松手落点：速度够大按方向换一档，慢放按距离取最近档；
 * 向下落到最低档以下（或甩过最低档、低于关闭阈值）返回 null 表示关闭。
 */
private fun resolveDetent(
    current: Float,
    velocity: Float,
    flingPx: Float,
    detents: List<Float>,
): Float? {
    val lowest = detents.first()
    val highest = detents.last()
    return when {
        // 向下甩：已在最低档（或更低）就关闭，否则落到下一档
        velocity > flingPx -> {
            if (current <= lowest + SnapEpsilon) {
                null
            } else {
                detents.lastOrNull { it < current - SnapEpsilon } ?: lowest
            }
        }
        // 向上甩：落到上一档，已经到顶就停在最高档
        velocity < -flingPx -> detents.firstOrNull { it > current + SnapEpsilon } ?: highest
        // 慢放：拖过最低档一半直接关闭，否则就近吸附
        current < lowest * BottomDrawerDefaults.DismissFraction -> null
        else -> detents.minByOrNull { abs(it - current) }
    }
}
