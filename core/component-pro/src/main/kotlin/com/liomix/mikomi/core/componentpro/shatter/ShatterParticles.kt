package com.liomix.mikomi.core.componentpro.shatter

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * 粉碎（Thanos 尘化）的粒子引擎：只认识「一张位图 + 屏幕密度 + 一个 Canvas」，
 * 不依赖 Compose、不认识被碎的是图片还是 Tag 还是卡片 —— 任何内容都先被 [Shatter]
 * 拍成位图再交给它，形态差异全在快照的 RGBA 与尺寸里，引擎不分叉。
 *
 * 粒子公式照 Telegram `thanos_vertex/fragment.glsl` 与 `ThanosEffect` 逐行移植：
 * - 网格：按目标粒径摊格，`count = 面积 / 粒径²` clamp 到 [10, 上限]；逐粒从格心复位，
 *   方向、初速、寿命由 `rand()` 给；
 * - 每帧：`particleFraction` 按时间与 `uv.x` 算尘化前沿；位置先加旧速度，速度再加
 *   横向外推 `19·sign(vx)·(1-effectFraction)` 与纵向 `-65`，寿命按 `1.2·dt·particleFraction` 扣减；
 * - 片元：贴图采样从格左上起、块边长 `gridSize + 1`，透明度按
 *   `clamp(particleTime, 0, .55) / .55` 淡出，为 0 即不可见；
 * - 结束：Telegram 用 `time > longevity + 0.9` 判死，但最后一粒尘的透明度早在
 *   `particleTime` 归零时就没了，后面全是空转；这里改用「全部粒子透明度归零」收尾。
 *
 * 与 Telegram GLES 管线唯一的实现差异在提交方式：这里没有 transform feedback，
 * 改用 `Canvas.drawVertices` + `BitmapShader` 把每个粒子画成一个带原图小块的四边形。
 * 受 Canvas 批绘制与 16 位索引约束，粒子上限低于 Telegram 的 3 / 6 / 12 万档，
 * 并分两档颗粒（见 [ShatterStyle]）：样式1 粗粒 2dp（上限 1.6 万）给大块内容，
 * 样式2 细粒照参考 `max(0.4dp, 1px)`（上限 3.2 万）给小件，粒数天然低于上限时与参考同样细。
 */
internal class ShatterParticles(
    bitmap: Bitmap,
    private val density: Float,
    style: ShatterStyle,
    particleLimit: Int? = null,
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

    /** 全场最久的一粒还剩多少粒子寿命（透明度归零即不可见），每帧在 [prepareFrame] 刷新 */
    private var maxParticleTime = 0f

    /** 全部尘粒已透明：再推进也画不出一个像素，动画到此收尾 */
    val isVanished: Boolean get() = maxParticleTime <= 0f

    init {
        // 网格：按样式的目标粒径算目标粒数，再摊成贴近宽高比的网格，差的一格用加行 / 加列补齐。
        // 粒子上限取样式上限与本次预算（批量同时播放时由调度方平分）中更小的一档，但不低于最少粒数
        val cap = (particleLimit ?: style.maxParticles)
            .coerceAtMost(style.maxParticles)
            .coerceAtLeast(MinParticles)
        val step = style.cellSizePx(density)
        val wanted = (width * height / (step * step)).toInt()
        val initialCount = wanted.coerceIn(MinParticles, cap)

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
        var maxTime = 0f
        for (i in 0 until count) {
            maxTime = max(maxTime, particleTime[i])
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
        maxParticleTime = maxTime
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

/** 样式1 粗粒的目标粒径（dp）：大块内容用，粒数少、开销低 */
private const val CoarseCellSizeDp = 2f

/**
 * 样式1 的粒子上限：每粒占 6 个顶点（位置 + 贴图坐标 + 顶点色）并由 CPU 填缓冲，
 * 1.6 万粒一帧只提交两次批绘制。
 */
private const val CoarseMaxParticles = 16_000

/** 样式2 细粒的目标粒径（dp）：照 Telegram-New `ThanosEffect` 的 `max(0.4dp, 1px)` */
private const val FineCellSizeDp = 0.4f

/**
 * 样式2 的粒子上限：小件面积小，粒数天然低于上限、颗粒与参考一样细；
 * 卡片这类中等面积撞上限时按 `面积 / 上限` 摊成约 1dp 的格距，仍比样式1 细一倍。
 * 4 批提交（上限 / [MaxBatchParticles]），比样式1 多一倍 CPU 量，只在小件 / 卡片上用。
 */
private const val FineMaxParticles = 32_000

/** 再小的内容也至少有几粒可散，不至于网格退化为一两格 */
private const val MinParticles = 10

/** 当前样式的目标粒径（px）：样式1 直接按 dp 换算；样式2 照参考下限取 1px */
private fun ShatterStyle.cellSizePx(density: Float): Float = when (this) {
    ShatterStyle.Coarse -> CoarseCellSizeDp * density
    ShatterStyle.Fine -> max(FineCellSizeDp * density, 1f)
}

/** 当前样式一屏最多铺多少粒 */
private val ShatterStyle.maxParticles: Int
    get() = when (this) {
        ShatterStyle.Coarse -> CoarseMaxParticles
        ShatterStyle.Fine -> FineMaxParticles
    }

/**
 * 单次 drawVertices 的粒子上限：移动端 GPU 只保证 16 位索引（65535 个顶点），
 * 每粒 6 个顶点，8000 粒 = 48000 顶点，留足余量；超过的分批提交。
 */
private const val MaxBatchParticles = 8_000

/** 时间尺度：`timeScale = 1.15f`（Animation 字段默认值） */
private const val TimeScale = 1.15f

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
