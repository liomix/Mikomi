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
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.theme.HapticToken
import com.liomix.mikomi.core.theme.Theme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 刷新组件的固定规格 */
object RefreshDefaults {
    /**
     * 两趟有效刷新之间的最短冷却（自上一趟结束起算）。
     *
     * 刷新都是真实网络请求：连续下拉、连点刷新 / 重试时若来一次发一次，对站点就是持续的
     * 重复请求。统一在这里挡掉，页面不用各写一套防抖。
     */
    const val MinIntervalMillis = 2_000L
}

/** 下拉指示器的圆底直径：托得住 22dp 的环，又不至于像个按钮 */
private val IndicatorSize = 44.dp

/** 进度环直径：四周留出圆底空白，与描边比例才顺眼 */
private val RingSize = 22.dp

/** 进度环线宽 */
private val RingStrokeWidth = 2.5.dp

/** 拉到底（阈值）时的纵向拉伸幅度：4% 以内读不出海报变形，再大就明显了 */
private const val PullStretchFactor = 0.04f

/**
 * 刷新控制器：全 App 唯一的刷新闸门，普通刷新与下拉刷新走同一条路。
 *
 * 刷新动作在创建控制器时就交给它，状态自洽，不依赖组合里再「挂载 / 卸载」：
 * - [isRefreshing]：正在刷新的那一趟为 true，下拉指示器 / 刷新按钮据此转圈；
 * - [isCoolingDown]：一趟结束后进入冷静期（[RefreshDefaults.MinIntervalMillis]），
 *   期间任何触发都被忽略，避免连续刷新把压力全丢给站点；
 * - [canRefresh]：此刻闸门是否放行，刷新按钮据此决定能不能点。
 *
 * 普通刷新（按钮、重试、自动触发）调 [refresh]；下拉刷新由 [Refresh] 内置手势调用
 * 同一条闸门 —— 同一时刻只有一趟在跑，不会并发叠加请求。
 */
@Stable
class RefreshState internal constructor(
    private val scope: CoroutineScope,
    private val onRefresh: suspend () -> Unit,
) {
    var isRefreshing by mutableStateOf(false)
        private set

    /** 冷却中：刚刷新完，短时间内不接新的刷新 */
    var isCoolingDown by mutableStateOf(false)
        private set

    /** 闸门此刻是否放行：不在刷新、也不在冷却 */
    val canRefresh: Boolean get() = !isRefreshing && !isCoolingDown

    /**
     * 普通刷新入口：与下拉刷新共用同一道闸门 —— 同时只跑一趟，跑完进入冷却。
     *
     * @return 是否真的发起了刷新；刷新中 / 冷却中返回 false
     */
    fun refresh(): Boolean {
        if (!canRefresh) return false
        isRefreshing = true
        scope.launch {
            try {
                onRefresh()
            } catch (e: CancellationException) {
                isRefreshing = false
                throw e
            } catch (_: Exception) {
                // 刷新失败由页面自己的错误态 / 空态承接；组件只保证转圈一定会停
            }
            isRefreshing = false
            isCoolingDown = true
            try {
                delay(RefreshDefaults.MinIntervalMillis)
            } finally {
                isCoolingDown = false
            }
        }
        return true
    }
}

/** 刷新内容区作用域：与刷新容器共享下拉进度 */
class RefreshScope internal constructor(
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
 * 下拉刷新进行中：由 [Refresh] 注入给它的内容，刷新闸门一进入刷新立刻为 true。
 *
 * 「刷新一触发就进入加载态、有骨架屏的内容亮骨架」是下拉刷新的组件规则，收在刷新组件里：
 * 带骨架屏的组件自己读这个本地值，把骨架显隐挂到它上面即可；页面只声明自己的业务加载态
 * （首次无数据等），不再手写 `isLoading = 业务加载 || refreshState.isRefreshing` 的拼装。
 */
val LocalRefreshing = compositionLocalOf { false }

/**
 * 建一份刷新控制器 —— 普通刷新的完整成品：给了刷新动作，[RefreshState.refresh] 立即可用。
 *
 * 按钮 / 重试 / 自动触发只调 [RefreshState.refresh]，单飞与冷却在控制器内统一处理，
 * 调用方不需要再写防抖或多入口互斥。需要下拉刷新时，再把这个控制器交给 [Refresh]：
 * 容器只加手势与指示器，不另起一套刷新逻辑；没有下拉手势的场景（如抽屉里的小标签）
 * 只持有控制器即可，不必套容器。
 *
 * 控制器在创建时即绑定动作与生命周期（组合内的协程作用域）：离开组合即随之取消，
 * 刷新中的那一趟也会收尾清零，不存在「建了但没挂上」的半成品状态。
 *
 * 刷新动作抛出的异常由页面自己的错误态 / 空态承接，组件不额外弹提示，
 * 只保证转圈一定会停并照常进入冷却。
 *
 * @param onRefresh 真正的刷新动作（挂起）：等它结束才停转圈并进入冷却
 */
@Composable
fun rememberRefreshState(onRefresh: suspend () -> Unit): RefreshState {
    val scope = rememberCoroutineScope()
    // rememberUpdatedState 返回稳定的 State 对象：闭包每次读到最新动作，重组不重建控制器
    val latestOnRefresh = rememberUpdatedState(onRefresh)
    return remember(scope) {
        RefreshState(scope) { latestOnRefresh.value() }
    }
}

/**
 * 下拉刷新容器：给同一个 [RefreshState] 接上 Material3 下拉手势与指示器，不另起刷新逻辑。
 *
 * - 页面先用 [rememberRefreshState] 建控制器（普通刷新的成品），需要下拉时再交给本容器；
 * - 拉到阈值给一次轻震，松手走控制器同一道闸门 —— 与页面上的刷新按钮共享单飞与冷却；
 * - 指示器贴在顶部，[topInset] 让开状态栏 / 顶栏留白；
 * - 刷新一开始就给内容注入 [LocalRefreshing]，内容里带骨架屏的组件立刻切到骨架态。
 *
 * 内容需要随下拉拉长时挂 `Modifier.pullStretch()`。
 *
 * @param state 页面持有的刷新控制器
 * @param modifier 容器修饰符
 * @param topInset 指示器距屏幕顶部的安全区高度
 * @param content 被下拉的页面内容
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Refresh(
    state: RefreshState,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    content: @Composable RefreshScope.() -> Unit,
) {
    val haptic = rememberHaptic()
    val pullState = rememberPullToRefreshState()
    // 阈值 = distanceFraction 到 1；derivedStateOf 把逐帧距离折成一次布尔翻转，只有「刚拉到位」才重组
    val thresholdReached by remember(pullState) { derivedStateOf { pullState.distanceFraction >= 1f } }
    LaunchedEffect(thresholdReached) {
        // 刷新中/冷却中不再震；拉回阈值以下再拉上来会重新震一次，符合重新蓄力的手感
        if (thresholdReached && state.canRefresh) {
            haptic(HapticToken.Tick)
        }
    }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { state.refresh() },
        modifier = modifier,
        state = pullState,
        indicator = {
            RefreshIndicator(
                fraction = { pullState.distanceFraction },
                isRefreshing = state.isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    // 让开状态栏/顶栏留白：贴着屏幕顶端的圆底会被吃掉一半
                    .padding(top = topInset + Theme.spacing.sm),
            )
        },
        content = {
            val scope = RefreshScope({ pullState.distanceFraction }, this)
            CompositionLocalProvider(LocalRefreshing provides state.isRefreshing) {
                scope.content()
            }
        },
    )
}

/**
 * 下拉指示器：圆底 + 一圈进度环。
 *
 * - 未刷新：弧长跟随 [fraction]（`distanceFraction`），读值放在 lambda 里，
 *   每帧变化的只是绘制而不是重组；
 * - 刷新中：切成不确定进度，环自己转。
 *
 * 距离与刷新状态分开传：距离每帧变、刷新状态一次刷新只变两次；合成一个参数会让
 * 刷新状态也被卷进逐帧读取。
 */
@Composable
private fun RefreshIndicator(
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
