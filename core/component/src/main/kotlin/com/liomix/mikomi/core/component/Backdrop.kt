package com.liomix.mikomi.core.component

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.theme.GlassDefaults
import com.liomix.mikomi.core.model.DefaultBlurRadius

/**
 * 背景源：一段内容被录进 [layer]，供上方的玻璃取景。
 *
 * 为什么要一个「源」而不是让 glass 自己糊：`Modifier.blur` 只能模糊**自己这一层**的内容，
 * 而玻璃本身是透明的，对透明层模糊等于糊空气。要糊的是「它背后的东西」，
 * Compose 没有读取兄弟节点绘制结果的接口 —— 只能由拥有那段内容的组合把它录下来，
 * 铺在下面的玻璃再从这份记录里取自己背后的一小块。
 *
 * 录的是**绘制指令**而不是重新组合一遍内容：后者会让列表有两份滚动状态，滚起来立刻露馅。
 *
 * 身份与配置分开：state 与 layer 只建一次，模糊半径 / 明暗 / 底色变化只更新字段，
 * 不会让已记下的坐标失效 —— 所以切明暗、拖模糊滑杆时不会闪回一帧薄纱。
 */
@Stable
class BackdropState internal constructor(
    internal val layer: GraphicsLayer,
) {
    /**
     * 内容区的坐标：玻璃靠它换算出「我在源里的位置」。
     *
     * 和玻璃自己的坐标一样是快照状态，但只在绘制阶段读：源移动时让取景方重绘，不触发重组。
     * 用 `neverEqualPolicy`：`onGloballyPositioned` 每次传的是同一个 `LayoutCoordinates` 实例。
     */
    internal var root: LayoutCoordinates? by mutableStateOf(null, neverEqualPolicy())

    /** API 31+ 且半径 > 0：没有 `RenderEffect` 时整个机制退化成薄纱玻璃，不再录制 */
    internal var enabled: Boolean by mutableStateOf(false)

    /** 录制时铺的页面底色：内容自己是透明的，不垫底色的话玻璃底下会露出清晰原件 */
    internal var color: Color by mutableStateOf(Color.Unspecified)


    /** 是否在前台稳定显示过（页面转场落定过）；离场转场期间据此冻结重录 */
    internal var hasBeenForeground: Boolean = false

    /**
     * 录制抑制计数。页面可以临时关掉（[suppressBackdrop]）。
     *
     * 关掉的原因很实在：录制是把**绘制指令**抄一份进图层，而 `AndroidView`（WebView、
     * 地图、视频）不是绘制指令，是另一棵真实的 View 树 —— 把它录进去会让 hwui 的变换栈
     * 递归到爆（native 崩在 `computeTransformImpl`，栈里几百帧同一个函数）。
     * 所以带 WebView 的页面必须说一声，那一屏退回薄纱玻璃。
     *
     * 用计数而不是布尔：过渡期两页可能同时在组合里，谁先 `onDispose` 都不该把另一页的抑制冲掉。
     */
    private var suppressCount by mutableIntStateOf(0)
    internal val recording: Boolean get() = suppressCount == 0

    internal fun suppress() {
        suppressCount++
    }

    internal fun release() {
        suppressCount--
    }
}

/**
 * 这一屏里有 `AndroidView` 这类**录不进图层**的子视图：告诉背景源这一屏别录。
 *
 * 进组合时关掉、离开时恢复，页面不用自己管状态。关掉的这一屏上，所有玻璃退回薄纱玻璃
 * （只透不糊）—— 这比让整棵树去试「能不能录」安全：能不能录取决于当前画了什么，
 * 只有页面自己知道。
 */
@Composable
fun suppressBackdrop() {
    val state = LocalBackdrop.current ?: return
    DisposableEffect(state) {
        state.suppress()
        onDispose { state.release() }
    }
}

/**
 * 当前的背景源。没有源（没套 [backdropSource]、或 API < 31）时玻璃保持薄纱玻璃。
 *
 * 用 `staticCompositionLocalOf`：它在整棵树上只提供一次，值也不随帧变化；
 * 变化的是里面那个 `root` 坐标，只有绘制阶段会读它。
 */
val LocalBackdrop = staticCompositionLocalOf<BackdropState?> { null }

/**
 * 是否身处 [backdropSource] 的子树里（即被录进背景层的内容自身）。
 *
 * 源的子树里再画玻璃是「自己录自己」：玻璃取景时 `drawLayer(源图层)` 会把对自身的引用
 * 写进源图层的绘制指令，hwui 构树时无限递归直接崩。所以由宿主在源内容外标记真值，
 * [Glass] 看到真值就退回薄纱玻璃（只透不糊）。
 *
 * 全局背景源只服务浮在源**之上**的层（底栏、顶栏、Toast）；页面内部的玻璃不该取这份景。
 */
val LocalInsideBackdropSource = staticCompositionLocalOf { false }

/**
 * 建一个背景源。放在页面最外层，把要当背景的内容用 [backdropSource] 标出来。
 *
 * ```kotlin
 * val backdrop = rememberBackdrop()
 * CompositionLocalProvider(LocalBackdrop provides backdrop) {
 *     Box {
 *         NavHost(…, modifier = Modifier.fillMaxSize().backdropSource(backdrop))
 *         BottomNavigationBar(…)   // 里面的 Glass 自动取景
 *     }
 * }
 * ```
 */
@Composable
fun rememberBackdrop(blurRadius: Dp = DefaultBlurRadius.dp): BackdropState {
    val layer = rememberGraphicsLayer()
    // 身份只建一次：后续配置变化只写字段，坐标与图层都不重建
    val state = remember(layer) { BackdropState(layer) }
    val background = MaterialTheme.colorScheme.background
    val radiusPx = with(LocalDensity.current) { blurRadius.toPx() }
    val enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurRadius > 0.dp

    // 必须在图层被画之前设好：`drawLayer` 读的是设置时的效果。
    // `TileMode.Clamp` 而不是 `Decal`：玻璃常常贴着屏幕边缘，Decal 会让最外圈发暗
    SideEffect {
        state.enabled = enabled
        state.color = background
        layer.renderEffect = if (enabled) BlurEffect(radiusPx, radiusPx, TileMode.Clamp) else null
        // 颜色调整挂在图层上（模糊之后生效）：模糊把颜色搅匀，不提饱和就像蒙了层灰
        layer.colorFilter = if (enabled) {
            ColorFilter.colorMatrix(
                ColorMatrix().apply { setToSaturation(GlassDefaults.Saturation) },
            )
        } else {
            null
        }
    }

    return state
}

/**
 * 把这段内容录进 [state]，并记下它在窗口里的位置 —— 玻璃靠这两个东西取景。
 *
 * 录制时先铺一层页面底色：内容自己是透明的（底色画在外层），只录内容的话模糊结果也是透明的，
 * 玻璃底下就会露出**清晰的**原件，看起来就是「怎么调都像没糊」。
 *
 * @param active 此刻有没有玻璃在取景。返回 false 时整帧跳过录制（绘制阶段读取，状态变化会
 *   触发重画）：页面上没有玻璃可见时（例如首页停在顶部、顶栏全透明）不必为一份没人读的快照
 *   每帧录整屏。重新变真时会立即补录当前帧，之后的取景照常拿到最新内容。
 */
fun Modifier.backdropSource(
    state: BackdropState,
    active: () -> Boolean = { true },
): Modifier = this
    .onGloballyPositioned { state.root = it }
    .drawWithContent {
        if (active() && state.enabled && state.recording) {
            state.layer.record {
                drawRect(state.color)
                this@drawWithContent.drawContent()
            }
        }
        drawContent()
    }

/**
 * 一块玻璃此刻背后的取景结果：**真毛玻璃与假毛玻璃的分界就在这里**。
 *
 * - [Ready]：背后内容可用 —— 真毛玻璃（模糊 + 打折染色）
 * - [Pending]：源可用但坐标还没就绪 —— 先整块不画，下一帧再取景，不画半成品
 * - [Unavailable]：没有源 / 被抑制 / 低版本 —— 假毛玻璃（薄纱：满染色 + 微光 + 描边）
 */
internal sealed interface BackdropSample {
    data object Unavailable : BackdropSample
    data object Pending : BackdropSample

    /** 可取景：平移量已经把「我」换算进源的坐标系 */
    class Ready(val offset: Offset, val layer: GraphicsLayer) : BackdropSample
}

/**
 * 问这块源此刻能不能给玻璃取景。
 *
 * 「为什么今天没模糊」只在这里回答一次 —— 以前这段判断散在 Glass 与取景绘制里三处，
 * 一边读 `enabled` / `recording`，一边再读 `root` 与坐标。
 */
internal fun BackdropState.sample(mine: LayoutCoordinates?): BackdropSample {
    if (!enabled || !recording) return BackdropSample.Unavailable
    val root = root ?: return BackdropSample.Pending
    if (mine == null || !root.isAttached || !mine.isAttached) return BackdropSample.Pending
    return BackdropSample.Ready(root.localPositionOf(mine), layer)
}

/**
 * 把源里「我背后那一段」画出来。
 *
 * 图层是在源的坐标系里录的（原点 = 内容左上角），所以要按自己的原点反向平移；
 * 平移到同一坐标系之后，超出自身边界的那部分已经被玻璃的 clip(shape) 裁掉了 —— 取景就是裁剪。
 */
internal fun DrawScope.drawBackdrop(sample: BackdropSample.Ready) {
    translate(-sample.offset.x, -sample.offset.y) {
        drawLayer(sample.layer)
    }
}

/**
 * 背景源宿主：把 [content] 录给浮在上面的玻璃取景，[overlay] 里的玻璃自动是真毛玻璃。
 *
 * 页面级顶栏（`BlurredTopBar`）和全局底栏宿主（`MikomiApp`）都用它 ——
 * 「提供源、把内容标成源内部、给覆盖层解除标记」这三件事只写一次，
 * 不再每个宿主各自拼一遍两个 CompositionLocalProvider 与 `backdropSource`。
 *
 * @param active 此刻有没有玻璃要取景，false 时整帧跳过录制
 * @param freezeRecordingWhileLeaving 页面离场转场期间冻结重录：离场页内容不再变化，顶栏玻璃沿用离场前
 *   已经录好的图层即可（画面不变），避免离场页在共享元素转场期间仍整屏重录；
 *   新进入的页此前没在前台稳定显示过（[BackdropState.hasBeenForeground] 为 false），照常录制。
 *   全局宿主包着整段路由转场，底栏玻璃背后的内容确实在变，不能冻结，保持默认 false。
 * @param overlay 浮在内容之上、可以取景的覆盖层
 * @param content 被录进源的内容（通常整页）
 */
@Composable
fun BackdropHost(
    state: BackdropState,
    modifier: Modifier = Modifier,
    active: () -> Boolean = { true },
    freezeRecordingWhileLeaving: Boolean = false,
    overlay: @Composable BoxScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val transitionSettled = LocalPageTransitionSettled.current
    // 转场落定过才记为「曾在后台稳定显示」，之后它若再离场，离场期间冻结重录
    if (freezeRecordingWhileLeaving) {
        SideEffect { if (transitionSettled) state.hasBeenForeground = true }
    }
    val recordActive = {
        // 只冻结「已稳定显示过且此刻正在离场转场」的旧页；新页首次进场照常录制
        val frozen = freezeRecordingWhileLeaving && state.hasBeenForeground && !transitionSettled
        !frozen && active()
    }
    CompositionLocalProvider(LocalBackdrop provides state) {
        Box(modifier = modifier) {
            // 被录的内容：标成源内部，里面的玻璃不做取景（否则自己录自己）
            CompositionLocalProvider(LocalInsideBackdropSource provides true) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .backdropSource(state, recordActive),
                ) {
                    content()
                }
            }
            // 覆盖层：浮在源之上，允许取景
            CompositionLocalProvider(LocalInsideBackdropSource provides false) {
                overlay()
            }
        }
    }
}
