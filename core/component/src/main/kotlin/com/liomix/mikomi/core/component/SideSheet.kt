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
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.theme.Theme
import kotlin.math.min
import kotlinx.coroutines.launch

/** 侧边抽屉的固定规格：宽度、遮罩与关闭阈值 */
object SideSheetDefaults {
    /** 面板宽度上限；窄屏按 [MaxWidthFraction] 等比收窄 */
    val Width = 360.dp

    /** 面板最多占父容器宽度的比例 */
    const val MaxWidthFraction = 0.86f

    /** 遮罩浓度：与底部抽屉一致，压暗一档分清前后 */
    const val ScrimAlpha = 0.32f

    /** 右滑关闭阈值：滑过一半松手即关闭，否则弹回 */
    const val DismissProgress = 0.5f

    /** 快速右滑关闭的速度阈值（dp/s） */
    val FlingVelocity = 600.dp

    /** 入场 / 退场的起始缩放：从右缘略小着滑入，展开到位放大回 1 */
    const val EnterScale = 0.92f
}

/**
 * 侧边抽屉：从右侧滑入的模态浮层，带压暗遮罩，支持点击遮罩、返回键与右滑关闭。
 * 放在页面根 `Box` 最上层，与页面内容并列；[visible] 由调用方受控，关闭意图经 [onDismissRequest] 回传。
 *
 * 进度由单一时钟驱动（`standardMs` + `enterEasing`）：位移与遮罩跟随同一进度，
 * 入场从右缘滑入、退场原路滑出，不缩放不变形；面板右滑 1:1 跟手，
 * 超过关闭阈值或快速右甩松手即关闭，否则弹回展开位置。
 * 面板为哑光实底 `surfaceContainerLow`，不画投影；返回键只在可见时注册。
 *
 * @param visible 是否显示
 * @param onDismissRequest 关闭意图回调；由调用方把 [visible] 置 false
 * @param width 面板宽度上限，窄屏自动按 [SideSheetDefaults.MaxWidthFraction] 收窄
 * @param shape 面板圆角，默认只圆左侧两角，贴住右缘不露缝
 * @param contentPadding 面板给内容的内边距；通栏内容传 `PaddingValues()`
 * @param content 抽屉内容；高度等于父容器高度，超出自行滚动
 */
@Composable
fun SideSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = SideSheetDefaults.Width,
    shape: Shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
    contentPadding: PaddingValues = PaddingValues(
        start = Theme.spacing.lg,
        end = Theme.spacing.lg,
        top = Theme.spacing.md,
        bottom = Theme.spacing.lg,
    ),
    content: @Composable ColumnScope.() -> Unit,
) {
    val motion = Theme.motion
    val settleSpec = tween<Float>(
        durationMillis = motion.standardMs,
        easing = motion.enterEasing,
    )
    val scope = rememberCoroutineScope()

    // 展开进度的唯一事实源：0 = 收在右缘外，1 = 完全展开
    val progress = remember { Animatable(0f) }
    // 退场动画结束前仍留在组合里；visible 变 false 后等进度收回 0 再卸载
    var mounted by remember { mutableStateOf(visible) }

    // 返回键只在可见时注册：后注册者优先，进组合越晚越能压过宿主与导航的处理
    if (visible) {
        BackHandler(onBack = onDismissRequest)
    }

    LaunchedEffect(visible) {
        if (visible) {
            mounted = true
            progress.animateTo(1f, settleSpec)
        } else if (mounted) {
            progress.animateTo(0f, settleSpec)
            mounted = false
        }
    }

    if (!visible && !mounted) return

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val panelWidthPx = min(
            constraints.maxWidth * SideSheetDefaults.MaxWidthFraction,
            with(density) { width.toPx() },
        )
        val panelWidth = with(density) { panelWidthPx.toDp() }
        val flingPx = with(density) { SideSheetDefaults.FlingVelocity.toPx() }

        val dragState = rememberDraggableState { delta ->
            // 右滑 delta > 0 → 进度减小；左滑反之（最小 0，不越过全开）
            scope.launch {
                progress.snapTo((progress.value + delta / panelWidthPx).coerceIn(0f, 1f))
            }
        }

        // 遮罩：透明度跟随展开进度，拖动 / 进出场与面板同步
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value * SideSheetDefaults.ScrimAlpha }
                .background(MaterialTheme.colorScheme.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "关闭",
                    onClick = onDismissRequest,
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(panelWidth)
                .fillMaxHeight()
                .graphicsLayer {
                    // 进度同时驱动位移与缩放：从右缘外略小着滑入，展开到位正好 1x；
                    // 缩放锚在右缘中点，缩小时向屏幕右边收，不会从中间飘出来
                    val t = progress.value
                    translationX = (1f - t) * panelWidthPx
                    scaleX = SideSheetDefaults.EnterScale +
                        (1f - SideSheetDefaults.EnterScale) * t
                    scaleY = scaleX
                    transformOrigin = TransformOrigin(1f, 0.5f)
                }
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    // 退场期间不再接受拖动，避免打断收回动画后停在半截
                    enabled = visible,
                    onDragStopped = { velocity ->
                        val shouldDismiss = progress.value < SideSheetDefaults.DismissProgress ||
                            velocity > flingPx
                        scope.launch {
                            if (shouldDismiss) {
                                onDismissRequest()
                            } else {
                                progress.animateTo(1f, settleSpec)
                            }
                        }
                    },
                )
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.End,
                    ),
                )
                .padding(contentPadding),
            content = content,
        )
    }
}
