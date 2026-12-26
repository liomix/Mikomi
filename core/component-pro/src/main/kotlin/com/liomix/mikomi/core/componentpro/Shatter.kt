package com.liomix.mikomi.core.componentpro

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * 粉碎（Thanos 尘化）动效 —— 照 Telegram 删除消息的 ThanosEffect 整条链移植。
 *
 * Telegram 的做法：删除消息时列表移除动画先 `prepareThanos` 标记条目，
 * `ChatListItemAnimator.animateRemoveImpl` 把整块 View 画进一张 Bitmap 再交给 `ThanosEffect`；
 * `ThanosEffect` 在 GLES 3.1 里用 `thanos_vertex/fragment.glsl` + transform feedback
 * 跑点精灵粒子：把画面切成网格碎片，按紫外线推进从左往右尘化，每片带随机初速、
 * 向外横推、整体上飘、寿命渐隐，最后换回原 View 由列表移除。
 *
 * Compose 没有 transform feedback，这里把同一套粒子公式原样放到帧循环里模拟，
 * 再把每个碎片当成一个带贴图的四边形，用一次 `Canvas.drawVertices` + `BitmapShader`
 * 批绘制出来 —— 与点精灵一样是「原图一小块采样到粒子位置」，只是顶点缓冲由 CPU 填。
 * 因此只有粒子数上限按绘制成本收了一档；网格算法、受力、时间尺度、寿命与死亡时刻
 * 均与源码一致，常量注释标出对应出处。
 *
 * 用法：控制器由页面 / 组件持有，[Shatter] 包住将被销毁的那一层；就绪后调
 * [ShatterState.shatter]，播完回调 [onShattered] 时调用方把这层摘掉。
 * ```kotlin
 * val shatter = rememberShatterState()
 * if (!revealed) {
 *     Shatter(state = shatter, onShattered = { revealed = true }, modifier = Modifier.matchParentSize()) {
 *         Image(model = R.drawable.cover_default, ...)
 *     }
 * }
 * // 真内容就绪后：
 * shatter.shatter()
 * ```
 *
 * 效果期间内容本体不再绘制（尺寸仍占位，不会引起列表跳动），粒子层接管全部绘制与触摸；
 * 粉碎过（[ShatterState.shatter] 成功后）内容不会再回来，即使调用方还没摘掉这一层。
 *
 * @param state 粉碎控制器：由 [rememberShatterState] 创建
 * @param onShattered 尘化播完（或抓帧失败直接收尾）后回调；调用方在此移除 / 替换这一层
 * @param modifier 外层修饰符；范围的尺寸由 [content] 决定
 * @param content 会被粉碎的内容
 */
@Composable
fun Shatter(
    state: ShatterState,
    onShattered: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current.density
    val layer = rememberGraphicsLayer()
    val latestOnShattered by rememberUpdatedState(onShattered)
    // 抓帧阶段：本帧把内容录进 layer（与日夜切换抓帧同一套做法）
    var capturing by remember { mutableStateOf(false) }
    // 尘化阶段：非空即正在播放；粒子状态本体只在帧循环里被修改
    var effect by remember { mutableStateOf<ShatterSimulation?>(null) }
    // 粉碎过就不再画内容：即使调用方迟了没摘掉这一层，残影也不会回来
    var consumed by remember { mutableStateOf(false) }
    // 帧号：只用来在绘制阶段失效重画，不承载数据
    var frame by remember { mutableLongStateOf(0L) }

    LaunchedEffect(state.request) {
        if (state.request == 0) return@LaunchedEffect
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

            val simulation = ShatterSimulation(snapshot.toSoftwareBitmap(), density)
            effect = simulation
            // 复位帧（time = 0）：先把原图碎片原样铺一帧，下一帧才开始推进
            frame++
            var lastFrameNanos = 0L
            while (!simulation.isDead) {
                val now = withFrameNanos { it }
                if (lastFrameNanos != 0L) {
                    simulation.advance((now - lastFrameNanos) / 1_000_000_000f)
                    frame++
                }
                lastFrameNanos = now
            }
            effect = null
            consumed = true
            latestOnShattered()
        } finally {
            // 无论播完、抓帧失败还是中途离屏取消，都把控制器放回可再次触发的空闲态
            state.finish()
        }
    }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier.drawWithContent {
                when {
                    // 已结成贴图 / 已粉碎：本体不画，由粒子层接管；布局尺寸仍由内容保持
                    consumed || effect != null -> Unit
                    capturing -> {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    }
                    else -> drawContent()
                }
            },
        ) {
            content()
        }

        if (effect != null) {
            ComposeCanvas(
                modifier = Modifier
                    .matchParentSize()
                    // 尘化期间吃掉所有触摸：条目马上要被移除，不该再响应点击
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    },
            ) {
                // 在绘制阶段读快照：帧号变化只重画这一层，不触发重组
                frame
                effect?.draw(drawContext.canvas.nativeCanvas)
            }
        }
    }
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

/**
 * 一个 Canvas 上要铺的粒子上限。
 *
 * Telegram 走 GPU transform feedback 点精灵，按设备性能档给 3 / 6 / 12 万粒；
 * 这里每粒要占 6 个顶点（位置 + 贴图坐标 + 顶点色）并由 CPU 填缓冲，
 * 收到 1.6 万粒：普通卡片上单粒约 4–6px，尘化观感仍是细沙，但一帧只提交一次批绘制。
 */
private const val MaxParticles = 16_000

/**
 * 单次 drawVertices 的粒子上限：移动端 GPU 只保证 16 位索引（65535 个顶点），
 * 每粒 6 个顶点，8000 粒 = 48000 顶点，留足余量；超过的分批提交。
 */
private const val MaxBatchParticles = 8_000

/** 时间尺度：`timeScale = 1.15f`（Animation 字段默认值） */
private const val TimeScale = 1.15f

/** 寿命：`longevity = 1.5f`，死亡判定 `time > longevity + 0.9f` */
private const val Longevity = 1.5f
private const val DisappearTail = 0.9f

/** 尘化前沿扫过速度系数：`uvOffset = .6f`（非图片编辑器） */
private const val UvOffset = 0.6f

/** 速度缩放：`scale = 1`（非图片编辑器为 .8f） */
private const val ParticleScale = 1f

/** 顶点着色器里的受力常量（逐条照抄） */
private const val InitSpeed = 260f
private const val PushX = 19f
private const val PullY = -65f
private const val FadeDecay = 1.2f
private const val FadeSpan = 0.55f
private const val EffectRamp = 0.35f
private const val ParticleRamp = 0.2f
private const val ParticleFractionBase = 0.1f

/**
 * 尘化粒子模拟 + 顶点缓冲。
 *
 * 一帧 = 一次 `advance`，公式与 `thanos_vertex.glsl` 逐行对应：
 * - 复位（首帧）：`uv` 按网格摊开，位置落到格心；方向、初速、粒子寿命由 `rand()` 给；
 * - 每帧：`particleFraction` 按时间与 `uv.x` 算尘化前沿；位置先加旧速度，速度再加
 *   横向外推 `19·sign(vx)·(1-effectFraction)` 与纵向 `-65`，寿命再按 `1.2·dt·particleFraction` 扣减；
 * - 片元：贴图采样 uv 起点是格子左上角、采样块边长 `gridSize + 1`，透明度按
 *   `clamp(particleTime, 0, .55) / .55` 淡出，为 0 即不可见。
 */
private class ShatterSimulation(
    bitmap: Bitmap,
    private val density: Float,
) {
    private val width = bitmap.width.toFloat()
    private val height = bitmap.height.toFloat()

    /** 每趟换种子：`(Math.random() * 2.)`，方向与寿命分布因此不同 */
    private val seed = Random.nextFloat() * 2f

    private val gridWidth: Int
    private val gridHeight: Int

    /** 格子边长（px）：`gridSize = max(viewWidth / gridWidth, viewHeight / gridHeight)` */
    private val cellSize: Float
    private val count: Int

    /** 归一化网格坐标：片元采样起点与尘化前沿都按它算，播放期间不变 */
    private val uvX: FloatArray
    private val uvY: FloatArray
    private val posX: FloatArray
    private val posY: FloatArray
    private val velX: FloatArray
    private val velY: FloatArray
    private val particleTime: FloatArray

    /** 每粒 6 个顶点（两个三角形），每条顶点带位置 / 贴图坐标 / 颜色 */
    private val vertexPositions: FloatArray
    private val vertexTexCoords: FloatArray
    private val vertexColors: IntArray

    private val paint = Paint().apply {
        shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        isAntiAlias = false
        // 对应 GL 的 GL_LINEAR
        isFilterBitmap = true
    }

    /** 模拟时间：`time += Δt · timeScale`，单位秒（含时间尺度） */
    private var time = 0f

    /** `time > longevity + .9f` 即整段动画结束 */
    val isDead: Boolean get() = time > Longevity + DisappearTail

    init {
        // 网格：原式子 p = max(dp(0.4), 1)，count = clamp(面积 / p², 10, 上限)
        val step = max(0.4f * density, 1f)
        val wanted = (width * height / (step * step)).toInt()
        val initialCount = wanted.coerceIn(10, MaxParticles)

        // 按宽高比把 count 摊成尽量接近目标的网格，多出来的用一次加行 / 加列补齐
        val aspect = width / height
        var gh = sqrt(initialCount / aspect).roundToInt().coerceAtLeast(1)
        var gw = (initialCount.toFloat() / gh).roundToInt().coerceAtLeast(1)
        while (gw * gh < initialCount) {
            if (gw.toFloat() / gh < aspect) gw++ else gh++
        }
        gridWidth = gw
        gridHeight = gh
        count = gw * gh
        cellSize = max(width / gw, height / gh)

        uvX = FloatArray(count)
        uvY = FloatArray(count)
        posX = FloatArray(count)
        posY = FloatArray(count)
        velX = FloatArray(count)
        velY = FloatArray(count)
        particleTime = FloatArray(count)
        vertexPositions = FloatArray(count * 12)
        vertexTexCoords = FloatArray(count * 12)
        vertexColors = IntArray(count * 6)

        // 复位帧（shader 里 reset > 0）：逐粒给初始位置、速度与寿命
        for (i in 0 until count) {
            val ux = (i % gw).toFloat() / gw
            val uy = (i / gw).toFloat() / gh
            uvX[i] = ux
            uvY[i] = uy
            // position = matrix * (uv + .5 / gridSize.xy)：格心
            posX[i] = (ux + 0.5f / gw) * width
            posY[i] = (uy + 0.5f / gh) * height
            val direction = rand(3f * ux, 3f * uy) * (2f * PI.toFloat())
            val speed = 0.1f + rand(5f * ux, 5f * uy) * (0.2f - 0.1f)
            velX[i] = cos(direction) * speed * InitSpeed * ParticleScale * density
            velY[i] = sin(direction) * speed * InitSpeed * ParticleScale * density
            particleTime[i] = (0.7f + rand(ux, uy) * (1.5f - 0.7f)) / TimeScale
        }

        // 贴图坐标固定：uvcenter = uv，uvsize = (gridSize + 1) / rectSize
        val patch = cellSize + 1f
        for (i in 0 until count) {
            val sx = uvX[i] * width
            val sy = uvY[i] * height
            val ex = sx + patch
            val ey = sy + patch
            val base = i * 12
            vertexTexCoords[base + 0] = sx
            vertexTexCoords[base + 1] = sy
            vertexTexCoords[base + 2] = ex
            vertexTexCoords[base + 3] = sy
            vertexTexCoords[base + 4] = ex
            vertexTexCoords[base + 5] = ey
            vertexTexCoords[base + 6] = sx
            vertexTexCoords[base + 7] = sy
            vertexTexCoords[base + 8] = ex
            vertexTexCoords[base + 9] = ey
            vertexTexCoords[base + 10] = sx
            vertexTexCoords[base + 11] = ey
        }

        prepareFrame()

    }

    /** 推进一帧；[deltaSeconds] 是真实经过秒数，内部乘时间尺度变成 shader 的 deltaTime */
    fun advance(deltaSeconds: Float) {
        val dt = deltaSeconds * TimeScale
        time += dt

        // effectFraction = max(0, min(.35, time)) / .35：前段控制横向推力的衰减
        val effectFraction = time.coerceIn(0f, EffectRamp) / EffectRamp

        for (i in 0 until count) {
            // particleFraction = clamp(.1 + time - uv.x * uvOffset, 0, .2) / .2
            val particleFraction = (ParticleFractionBase + time - uvX[i] * UvOffset)
                .coerceIn(0f, ParticleRamp) / ParticleRamp
            if (particleFraction <= 0f) continue

            // 先按旧速度移动，再用同一份 dt 更新速度（与 shader 顺序一致）
            posX[i] += velX[i] * dt * particleFraction
            posY[i] += velY[i] * dt * particleFraction
            val vx = velX[i]
            velX[i] += PushX * (if (vx > 0f) 1f else -1f) * (1f - effectFraction) *
                dt * density * particleFraction
            velY[i] += PullY * dt * density * particleFraction
            particleTime[i] = max(0f, particleTime[i] - FadeDecay * dt * particleFraction)
        }

        prepareFrame()
    }

    /** 把当前粒子状态写进顶点缓冲：一个粒子两三角形，透明度走顶点色的 alpha */
    private fun prepareFrame() {
        val patch = cellSize + 1f
        val half = patch * 0.5f
        for (i in 0 until count) {
            val left = posX[i] - half
            val top = posY[i] - half
            val right = left + patch
            val bottom = top + patch

            val p = i * 12
            vertexPositions[p + 0] = left
            vertexPositions[p + 1] = top
            vertexPositions[p + 2] = right
            vertexPositions[p + 3] = top
            vertexPositions[p + 4] = right
            vertexPositions[p + 5] = bottom
            vertexPositions[p + 6] = left
            vertexPositions[p + 7] = top
            vertexPositions[p + 8] = right
            vertexPositions[p + 9] = bottom
            vertexPositions[p + 10] = left
            vertexPositions[p + 11] = bottom

            // 片元 alpha = clamp(particleTime, 0, .55) / .55；寿命到顶前恒为 1
            val alpha = particleTime[i].coerceIn(0f, FadeSpan) / FadeSpan
            val color = if (alpha <= 0f) {
                0
            } else {
                (alpha * 255f + 0.5f).toInt().coerceIn(0, 255) shl 24 or 0x00FFFFFF
            }
            val c = i * 6
            for (k in 0 until 6) vertexColors[c + k] = color
        }
    }

    /**
     * 分批绘制全部粒子：贴图坐标直接映射到原图小块，等价于 GL 点精灵采样。
     *
     * 注意 `drawVertices` 的 `vertexCount` 是**数组里的值个数**（每个顶点 2 个 float，
     * 即逻辑顶点数的 2 倍），不是逻辑顶点数 —— 传逻辑顶点数只会画出前半段三角形。
     * `verts/texs` 每粒 12 个 float，`colors` 每粒 6 个 int。
     *
     * 移动端 GPU 只保证 16 位索引（单次 ≤ 65535 个逻辑顶点）；每粒 6 个顶点按批拆开，
     * 8000 粒一批 = 48000 个逻辑顶点，留足余量。
     */
    fun draw(canvas: Canvas) {
        var start = 0
        while (start < count) {
            val batch = minOf(MaxBatchParticles, count - start)
            canvas.drawVertices(
                Canvas.VertexMode.TRIANGLES,
                batch * 12,
                vertexPositions,
                start * 12,
                vertexTexCoords,
                start * 12,
                vertexColors,
                start * 6,
                null,
                0,
                0,
                paint,
            )
            start += batch
        }
    }

    /** 与 `thanos_vertex.glsl` 的 `rand(vec2 n)` 同式（种子取 `4.1414 - seed * .42`） */
    private fun rand(x: Float, y: Float): Float {
        val dot = x * 12.9898f + y * (4.1414f - seed * 0.42f)
        val value = sin(dot) * 43758.5453f
        return value - floor(value)
    }
}
