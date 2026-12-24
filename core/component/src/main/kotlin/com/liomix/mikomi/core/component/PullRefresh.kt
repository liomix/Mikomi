package com.liomix.mikomi.core.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.core.theme.HapticToken

/** 下拉指示器的圆底直径：托得住 22dp 的环，又不至于像个按钮 */
private val IndicatorSize = 44.dp

/** 进度环直径：四周留出圆底空白，与描边比例才顺眼 */
private val RingSize = 22.dp

/** 进度环线宽 */
private val RingStrokeWidth = 2.5.dp

/** 拉到底（阈值）时的纵向拉伸幅度：4% 以内读不出海报变形，再大就明显了 */
private const val PullStretchFactor = 0.04f

/** 下拉刷新内容区作用域：与刷新容器共享下拉进度 */
class PullRefreshScope internal constructor(
    private val fraction: () -> Float,
    boxScope: BoxScope,
) : BoxScope by boxScope {
    /** 把内容从顶部拉长（锚点固定顶部中点）；进度只在绘制阶段读，不触发重组 */
    fun Modifier.pullStretch(): Modifier = graphicsLayer {
        val pulled = fraction().coerceIn(0f, 1f)
        scaleY = 1f + pulled * PullStretchFactor
        transformOrigin = TransformOrigin(0.5f, 0f)
    }
}

/**
 * 下拉刷新容器：统一的 Material3 下拉手势 + 纯进度环指示器。
 *
 * - [topInset] 让开状态栏等安全区，指示器会落在其下方再留一档；
 * - 内容需要随下拉拉长时，在内容里挂 `Modifier.pullStretch()`；
 * - 拉到阈值给一次轻震，松手触发刷新不再追加；
 * - [isRefreshing] 由页面持有，容器不猜是否该转。
 *
 * @param isRefreshing 是否正在刷新
 * @param onRefresh 越过阈值松手时回调
 * @param state 下拉状态；页面需要额外联动时在外部传入
 * @param topInset 指示器距屏幕顶部的安全区高度
 * @param content 被下拉的页面内容
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    state: PullToRefreshState = rememberPullToRefreshState(),
    topInset: Dp = 0.dp,
    content: @Composable PullRefreshScope.() -> Unit,
) {
    val haptic = rememberHaptic()
    // 阈值 = distanceFraction 到 1；derivedStateOf 把逐帧距离折成一次布尔翻转，只有「刚拉到位」才重组
    val armed by remember(state) { derivedStateOf { state.distanceFraction >= 1f } }
    LaunchedEffect(armed) {
        // 刷新中不再震；拉回阈值以下再拉上来会重新震一次，符合重新蓄力的手感
        if (armed && !isRefreshing) {
            haptic(HapticToken.Tick)
        }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        indicator = {
            PullRefreshIndicator(
                fraction = { state.distanceFraction },
                isRefreshing = isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    // 让开状态栏/顶栏留白：贴着屏幕顶端的圆底会被吃掉一半
                    .padding(top = topInset + Theme.spacing.sm),
            )
        },
        content = {
            PullRefreshScope({ state.distanceFraction }, this).content()
        },
    )
}

/**
 * 下拉指示器：圆底 + 一圈进度环。
 *
 * - 未刷新：弧长跟随 [fraction]（`State.distanceFraction`），读值放在 lambda 里，
 *   每帧变化的只是绘制而不是重组；
 * - 刷新中：切成不确定进度，环自己转。
 *
 * 距离与刷新状态分开传：距离每帧变、刷新状态一次刷新只变两次；合成一个参数会让
 * 刷新状态也被卷进逐帧读取。
 */
@Composable
private fun PullRefreshIndicator(
    fraction: () -> Float,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.graphicsLayer {
            // 拉到 10% 之后才开始显现：手指刚碰到就冒出一整块圆，像误触
            val appear = if (isRefreshing) 1f else ((fraction() - 0.1f) / 0.9f).coerceIn(0f, 1f)
            alpha = appear
            val scale = 0.72f + 0.28f * appear
            scaleX = scale
            scaleY = scale
        },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = Theme.elevation.subtle,
    ) {
        Box(
            modifier = Modifier.size(IndicatorSize),
            contentAlignment = Alignment.Center,
        ) {
            if (isRefreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(RingSize),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    strokeWidth = RingStrokeWidth,
                )
            } else {
                CircularProgressIndicator(
                    progress = { fraction().coerceIn(0f, 1f) },
                    modifier = Modifier.size(RingSize),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    strokeWidth = RingStrokeWidth,
                )
            }
        }
    }
}
