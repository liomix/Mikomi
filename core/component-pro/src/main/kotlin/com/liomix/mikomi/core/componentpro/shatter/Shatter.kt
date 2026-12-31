package com.liomix.mikomi.core.componentpro.shatter

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics

/**
 * 粉碎（Thanos 尘化）动效 —— 照 Telegram 删除消息的 ThanosEffect 整条链移植。
 *
 * Telegram 的做法：删除消息时列表移除动画先 `prepareThanos` 标记条目，
 * `ChatListItemAnimator.animateRemoveImpl` 把整块 View 画进一张 Bitmap 再交给 `ThanosEffect`；
 * `ThanosEffect` 在 GLES 3.1 里用 `thanos_vertex/fragment.glsl` + transform feedback
 * 跑点精灵粒子：把画面切成网格碎片，按紫外线推进从左往右尘化，每片带随机初速、
 * 向外横推、整体上飘、寿命渐隐，最后换回原 View 由列表移除。
 *
 * 这里只负责「拍什么、什么时候拍、什么时候摘」；粒子公式与批绘制在
 * [ShatterParticles] 里，引擎只吃一张位图、密度与 [ShatterStyle]，不认识被碎的是什么。
 * 颗粒两档：默认 [ShatterStyle.Fine]（样式2，照 Telegram-New 的 0.4dp 细粒，给卡片 / 标签这类小件）；
 * 整屏大图（轮播默认图）显式传 [ShatterStyle.Coarse]（样式1，2dp 粗粒，控制开销）。
 *
 * ## 绘制层级
 * 放在 [ShatterHost] 子树里时，尘粒统一交给宿主层画在**整块内容之上、顶栏 / 浮层之下**：
 * 位置按抓帧时条目相对宿主的偏移冻结，不受后续补位条目 z 序影响（删第几张观感一致），
 * 收拢占位时尘粒仍留在原处飘完。子树里没有宿主时退化为就地画在自身层级（轮播默认图这类
 * 本就在内容最上层的场景）。
 *
 * ## 内容契约（Tag / 卡片 / 图片都走同一个入口，不按类型分叉）
 * - 快照是 [content] 自身的自绘像素（`GraphicsLayer.toImageBitmap`）：图片、文字、圆角、
 *   边框、渐变、半透明底都原样进入粒子，透明区域天然不产尘粒；
 * - **只含 Compose 绘制**：`AndroidView` / `SurfaceView` / `WebView` / 视频表面不在快照里，
 *   这类宿主请用普通显隐，不要包进 [Shatter]；
 * - **只拍自身 bounds**：超出节点的内容（阴影、溢出角标）会被快照裁掉；父容器若做了
 *   clip（圆角裁剪容器等），飞出的尘埃同样会被裁 —— 要碎的元素放在不裁剪的容器里；
 * - **生命周期**：内容在播放期仍参与布局（不画但占位，列表不跳动），调用方只能在
 *   [onShattered] 里把节点 / 数据摘掉；从 [ShatterState.shatter] 成功那刻起，内容语义
 *   （读屏、点击）立即清空、触摸被粒子层吃掉；
 * - **一个 [ShatterState] 对应一个将被销毁的节点**：列表里多个 Tag / 卡片各持一个；
 *   整卡 / 整行一起删就包外层容器一次碎，不做跨节点群组。
 *
 * 用法（Tag 与卡片等价，尺寸由内容自己决定）：
 * ```kotlin
 * val shatter = rememberShatterState()
 * Shatter(state = shatter, onShattered = { viewModel.remove(tag.id) }) {
 *     Tag(text = tag.text, onClick = { shatter.shatter() })
 * }
 * ```
 *
 * 粉碎过（[ShatterState.shatter] 成功后）内容不会再回来，即使调用方还没摘掉这一层。
 *
 * @param state 粉碎控制器：由 [rememberShatterState] 创建
 * @param onShattered 尘化播完（或抓帧失败直接收尾）后回调；调用方在此移除 / 替换这一层
 * @param onDustStarted 抓帧完成、尘粒开始播放时回调一次；宿主可此刻先收拢占位，让列表立刻让位，
 *   尘粒继续飘在已经让出的空间上方，不用等尘埃落定再动列表
 * @param modifier 外层修饰符；范围的尺寸由 [content] 决定
 * @param style 颗粒样式：默认 [ShatterStyle.Fine]（样式2 细粒），大块内容用 [ShatterStyle.Coarse]（样式1 粗粒）
 * @param content 会被粉碎的内容（任意 Compose 自绘内容）
 */
@Composable
fun Shatter(
    state: ShatterState,
    onShattered: () -> Unit,
    onDustStarted: () -> Unit = {},
    modifier: Modifier = Modifier,
    style: ShatterStyle = ShatterStyle.Fine,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current.density
    val layer = rememberGraphicsLayer()
    val host = LocalShatterHost.current
    val latestOnShattered by rememberUpdatedState(onShattered)
    val latestOnDustStarted by rememberUpdatedState(onDustStarted)
    // 记内容节点的布局坐标：抓帧完成时换算尘粒相对宿主的偏移
    val coordinates = remember { ContentCoordinates() }
    // 抓帧阶段：本帧把内容录进 layer（与日夜切换抓帧同一套做法）
    var capturing by remember { mutableStateOf(false) }
    // 尘化阶段：非空即正在播放；粒子状态本体只在帧循环里被修改
    var dust by remember { mutableStateOf<ShatterDust?>(null) }
    // 粉碎过就不再画内容：即使调用方迟了没摘掉这一层，残影也不会回来
    var consumed by remember { mutableStateOf(false) }

    LaunchedEffect(state.request) {
        if (state.request == 0) return@LaunchedEffect
        var activeDust: ShatterDust? = null
        try {
            capturing = true
            val snapshot = try {
                // 状态写入 → 重绘 → 落进图层至少隔一帧；等两帧再抓，顺序与 MikomiApp 抓帧一致。
                // 这两帧里下层内容也有机会先画上一帧，揭晓时下面不会还是空白
                withFrameNanos { }
                withFrameNanos { }
                runCatching { layer.toImageBitmap() }.getOrNull()
            } finally {
                capturing = false
            }
            if (snapshot == null) {
                // 抓帧失败（预期外）：不演了，直接交给调用方收尾
                consumed = true
                latestOnShattered()
                return@LaunchedEffect
            }

            val particles = ShatterParticles(
                snapshot.toSoftwareBitmap(),
                density,
                style
            )
            // 有宿主时换算条目左上角在宿主画布里的平移量；任一坐标未就绪就退回就地绘制
            val contentPos = coordinates.value?.positionInWindow()
            val hostPos = host?.coordinates?.positionInWindow()
            val hosted = contentPos != null && hostPos != null
            val active = ShatterDust(
                particles = particles,
                offsetX = if (contentPos != null && hostPos != null) contentPos.x - hostPos.x else 0f,
                offsetY = if (contentPos != null && hostPos != null) contentPos.y - hostPos.y else 0f,
                hosted = hosted,
            )
            activeDust = active
            dust = active
            if (hosted) host?.add(active)
            // 复位帧（time = 0）：先把原图碎片原样铺一帧，下一帧才开始推进
            active.frame++
            latestOnDustStarted()
            var lastFrameNanos = 0L
            while (!particles.isVanished) {
                val now = withFrameNanos { it }
                if (lastFrameNanos != 0L) {
                    particles.advance((now - lastFrameNanos) / 1_000_000_000f)
                    active.frame++
                }
                lastFrameNanos = now
            }
            if (hosted) host?.remove(active)
            activeDust = null
            dust = null
            consumed = true
            latestOnShattered()
        } finally {
            // 中途离屏取消时把宿主上的粒子摘掉，不留幽灵尘粒
            activeDust?.let { stale ->
                if (stale.hosted) host?.remove(stale)
                if (dust === stale) dust = null
            }
            // 无论播完、抓帧失败还是中途离屏取消，都把控制器放回可再次触发的空闲态
            state.finish()
        }
    }

    // 从触发那一刻起（含抓帧两帧）到销毁：隐藏内容不绘制，且不再接收语义与点击
    val destroying = state.isShattering || consumed
    val activeDust = dust
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .onGloballyPositioned { coordinates.value = it }
                .drawWithContent {
                    when {
                        // 已结成贴图 / 已粉碎：本体不画，由粒子层接管；布局尺寸仍由内容保持
                        consumed || activeDust != null -> Unit
                        capturing -> {
                            layer.record { this@drawWithContent.drawContent() }
                            drawLayer(layer)
                        }
                        else -> drawContent()
                    }
                }
                // 已碎的节点立即退出无障碍树：不再被读屏念到、也不再暴露点击动作
                .then(if (destroying) Modifier.clearAndSetSemantics {} else Modifier),
        ) {
            content()
        }

        if (activeDust != null || state.isShattering) {
            ComposeCanvas(
                modifier = Modifier
                    .matchParentSize()
                    // 从触发起吃掉所有触摸：正在销毁的条目（抓帧期也）不该再响应点击
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    },
            ) {
                // 宿主接管时这一层只挡触摸；没有宿主（如轮播默认图）才就地画。
                // 绘制阶段读帧号：帧号变化只重画这一层，不触发重组
                if (activeDust != null && !activeDust.hosted) {
                    activeDust.frame
                    activeDust.particles.draw(drawContext.canvas.nativeCanvas)
                }
            }
        }
    }
}

/** 内容节点最新布局坐标的容器：写入不触发重组，只在抓帧完成时读一次 */
private class ContentCoordinates {
    var value: LayoutCoordinates? = null
}

/**
 * 尘化颗粒样式：两档，按被碎内容的大小在调用处显式选，不在运行时按尺寸猜。
 *
 * - [Coarse]（样式1 粗粒）：2dp 一格、上限 1.6 万粒；给轮播默认图这类大面积内容，控制 CPU 批绘制开销；
 * - [Fine]（样式2 细粒）：照 Telegram-New `ThanosEffect` 的 0.4dp 一格（最小 1px）、上限 3.2 万粒；
 *   给卡片、标签这类小件 —— 面积小，粒数天然落进上限内，颗粒与参考一样细；面积超过上限时
 *   仍按公式以 `面积 / 上限` 摊大格距，不会超预算。
 */
enum class ShatterStyle {
    /** 样式1：2dp 粗粒，大块内容用 */
    Coarse,

    /** 样式2：0.4dp 细粒（最小 1px），小件默认用 */
    Fine,
}

/**
 * 粉碎控制器：触发入口与播放状态，交给 [Shatter] 即可用，不依赖组合里的挂载 / 绑定。
 *
 * [shatter] 递增请求号让组件启动一次粉碎；[isShattering] 从触发起为真到播完（抓帧也算），
 * 期间重复触发直接忽略 —— 不靠调用方自己防连点。
 */
@Stable
class ShatterState internal constructor() {
    /** 请求号：每次触发 +1；0 表示从未触发，组件以它作为启动键 */
    internal var request by mutableIntStateOf(0)
        private set

    /** 是否正在粉碎（含抓帧与播放），期间 [shatter] 无效 */
    var isShattering by mutableStateOf(false)
        private set

    /**
     * 触发粉碎：当前内容被拍成贴图并尘化，播完回调组件的 `onShattered`。
     *
     * @return 是否真的发起；正在粉碎时返回 false
     */
    fun shatter(): Boolean {
        if (isShattering) return false
        isShattering = true
        request++
        return true
    }

    internal fun finish() {
        isShattering = false
    }
}

/** 建一份粉碎控制器；页面 / 组件持有它，[Shatter] 与外部触发共用同一份状态 */
@Composable
fun rememberShatterState(): ShatterState = remember { ShatterState() }

/** 取得一份软件 ARGB_8888 位图供 BitmapShader 采样：硬件位图不能直接当 shader 贴图 */
private fun ImageBitmap.toSoftwareBitmap(): Bitmap {
    val source = asAndroidBitmap()
    if (source.config != Bitmap.Config.HARDWARE) return source
    return source.copy(Bitmap.Config.ARGB_8888, false)
}
