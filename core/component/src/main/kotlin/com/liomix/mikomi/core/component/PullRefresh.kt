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
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.core.designsystem.feedback.HapticToken

/** 下拉指示器的圆底直径：托得住 22dp 的环，又不至于像个按钮 */
private val IndicatorSize = 44.dp

/** 进度环直径：四周留出圆底空白，与描边比例才顺眼 */
private val RingSize = 22.dp

/** 进度环线宽 */
private val RingStrokeWidth = 2.5.dp

/** 拉到底（阈值）时的纵向拉伸幅度：4% 以内读不出海报变形，再大就明显了 */
private const val PullStretchFactor = 0.04f

/**
 * 下拉刷新容器：统一的 Material3 下拉手势 + 自定义「纯进度环」指示器。
 *
 * ## 为什么不用默认指示器
 * M3 默认是带箭头或箭头的圆形提示，读起来像「操作按钮 / 还能再拉」；
 * 这里只保留**纯进度环**：未达到阈值时弧长跟随下拉距离，刷新中切换为自转，
 * 不表达方向、也不罗列文案 —— 只说明「在拉」和「在刷」两件事。
 *
 * ## 使用约定
 * - 指示器位置默认贴着顶部；[topInset] 给状态栏等安全区（如 `statusBarTop + spacing.xs`），
 *   指示器会落在安全区下方并再留 [Theme.spacing.sm]；
 * - 想把内容一起「顺着下拉拽长」，把同一个 [PullToRefreshState] 传给
 *   [pullStretch]：进度在绘制阶段读，不随手指位移重组列表；
 * - [isRefreshing] 只由调用方持有：页面自己维护在途状态，容器不猜是否该转；
 * - 拉到阈值（松手即刷）时给一次 [HapticToken.Tick] 轻震：这是「已经到位、可以松手」的跟手确认，
 *   只在此刻震一次，松手触发刷新不再追加第二次，避免连震成噪音。
 *
 * @param isRefreshing 是否正在刷新；true 时显示自转进度环
 * @param onRefresh 越过阈值松手时回调（由页面触发实际刷新）
 * @param state 下拉状态；页面需要联动内容拉伸时在外部 [rememberPullToRefreshState] 后传入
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
    content: @Composable BoxScope.() -> Unit,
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
        content = content,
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

/**
 * 下拉时把内容从顶部拉长（锚点固定在顶部中点），像「从上面拽住一块布」。
 *
 * 读值在 `graphicsLayer` 的绘制阶段进行：下拉时距离每帧变化，不会触发内容重组或列表重排。
 * 系数限制在 [PullStretchFactor]，只拽长 4%，避免海报出现肉眼可见的纵向变形。
 *
 * @param fraction 下拉进度（传 `state.distanceFraction`），内部自行裁剪到 0..1
 */
fun Modifier.pullStretch(fraction: () -> Float): Modifier = graphicsLayer {
    val pulled = fraction().coerceIn(0f, 1f)
    scaleY = 1f + pulled * PullStretchFactor
    transformOrigin = TransformOrigin(0.5f, 0f)
}
