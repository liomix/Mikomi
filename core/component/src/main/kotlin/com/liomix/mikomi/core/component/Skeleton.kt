package com.liomix.mikomi.core.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate

/** 骨架屏扫光方向 */
enum class SkeletonDirection {
    /** 高光带从左往右扫（左右扫光） */
    Horizontal,

    /** 高光带从上往下扫（上下扫光） */
    Vertical,
}

object SkeletonDefaults {
    /** 一轮扫光时长：慢到能读成「正在加载」，又不至于停在那里不动 */
    const val SweepMs = 1200

    /** 占位底色：用 onSurface 的透明度，明暗主题各自成立 */
    const val BaseAlpha = 0.08f

    /** 扫光高光：白色半透明，在底色上滚过一道亮带 */
    const val HighlightAlpha = 0.5f

    /** 高光带长度占所在边长的比例 */
    const val BandFraction = 0.6f
}

/**
 * 一组共用同一拍扫光的骨架屏。
 *
 * 列表首屏可能同时挂十几张骨架卡片；每块 [Skeleton] 各自建 `InfiniteTransition` 会让
 * 每个卡片各有一个帧回调。把它包在页面/列表外，整组只留一个时钟，扫光仍同步。
 * 不包时 [Skeleton] 自己起一个，单独使用行为不变。
 */
private val LocalSkeletonSweep = staticCompositionLocalOf<(() -> Float)?> { null }

@Composable
fun SkeletonGroup(
    content: @Composable () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "skeleton-group")
    val sweep = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = SkeletonDefaults.SweepMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "skeleton-sweep",
    )
    val sweepValue: () -> Float = { sweep.value }
    CompositionLocalProvider(LocalSkeletonSweep provides sweepValue, content = content)
}

/**
 * 骨架屏占位块：一块圆角灰底 + 一道循环扫过的亮带。
 *
 * 尺寸和形状都由调用方给：传 `fillMaxWidth().aspectRatio(2f / 3f)` 就是封面占位，
 * 传 `height(12.dp)` 就是标题占位；组件只负责「占位 + 扫光」这一件事。
 *
 * [direction] 决定扫光方向：列表横向排的卡片用 [SkeletonDirection.Horizontal]（左右扫光），
 * 纵向条目用 [SkeletonDirection.Vertical]（上下扫光）。
 *
 * 进度在绘制阶段读取（`sweep.value`），逐帧只重绘、不触发重组；高光刷子按尺寸缓存一次，
 * 每帧只平移绘制，不在每个骨架块里重新创建渐变。
 *
 * @param modifier 决定占位块的尺寸与位置
 * @param direction 扫光方向，默认左右
 * @param shape 占位块圆角
 */
@Composable
fun Skeleton(
    modifier: Modifier = Modifier,
    direction: SkeletonDirection = SkeletonDirection.Horizontal,
    shape: Shape = RectangleShape,
) {
    val sharedSweep = LocalSkeletonSweep.current
    val sweep: () -> Float = if (sharedSweep != null) {
        sharedSweep
    } else {
        val transition = rememberInfiniteTransition(label = "skeleton")
        val ownSweep = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = SkeletonDefaults.SweepMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "skeleton-sweep",
        )
        val value: () -> Float = { ownSweep.value }
        value
    }
    val baseColor = MaterialTheme.colorScheme.onSurface.copy(alpha = SkeletonDefaults.BaseAlpha)
    val highlightColor = Color.White.copy(alpha = SkeletonDefaults.HighlightAlpha)

    Box(
        modifier = modifier
            .clip(shape)
            .drawWithCache {
                val length = when (direction) {
                    SkeletonDirection.Horizontal -> size.width
                    SkeletonDirection.Vertical -> size.height
                }
                val band = length * SkeletonDefaults.BandFraction
                val bandBrush = if (band > 0f) {
                    Brush.linearGradient(
                        colors = listOf(Color.Transparent, highlightColor, Color.Transparent),
                        start = Offset.Zero,
                        end = if (direction == SkeletonDirection.Horizontal) {
                            Offset(band, 0f)
                        } else {
                            Offset(0f, band)
                        },
                    )
                } else {
                    null
                }
                onDrawBehind {
                    drawRect(baseColor)
                    if (bandBrush == null) return@onDrawBehind
                    // 亮带从屏幕外滚到另一侧外：两端起点/终点都在占位块外，画面不会出现硬切边
                    val head = -band + (length + band) * sweep()
                    if (direction == SkeletonDirection.Horizontal) {
                        translate(left = head) {
                            drawRect(
                                brush = bandBrush,
                                topLeft = Offset.Zero,
                                size = Size(band, size.height),
                            )
                        }
                    } else {
                        translate(top = head) {
                            drawRect(
                                brush = bandBrush,
                                topLeft = Offset.Zero,
                                size = Size(size.width, band),
                            )
                        }
                    }
                }
            },
    )
}
