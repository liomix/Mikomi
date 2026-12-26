package com.liomix.mikomi.core.componentpro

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
 * - 死亡：`time > longevity + 0.9`（`longevity = 1.5`、`timeScale = 1.15`）。
 *
 * 与 Telegram GLES 管线唯一的实现差异在提交方式：这里没有 transform feedback，
 * 改用 `Canvas.drawVertices` + `BitmapShader` 把每个粒子画成一个带原图小块的四边形。
 * 受 Canvas 批绘制与 16 位索引约束，粒子上限收为 [MaxParticles]、单次提交按
 * [MaxBatchParticles] 分批；粒径按 2dp 定（见 [DustCellSizeDp]），让不同尺寸的内容
 * 看起来是同一种尘，而不是小 Tag 碎成上千微粒、大图才成粒。
 */
internal class ShatterParticles(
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
        // 网格：按统一粒径算目标粒数，再摊成贴近宽高比的网格，差的一格用加行 / 加列补齐
        val step = DustCellSizeDp * density
        val wanted = (width * height / (step * step)).toInt()
        val initialCount = wanted.coerceIn(MinParticles, MaxParticles)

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

/**
 * 目标尘粒边长（dp）：Telegram 原式取 0.4dp 配 12 万粒，这里 Canvas 批绘制预算收到
 * 1.6 万粒，粒径放大到 2dp —— 小 Tag 不会被铺成一两千粒微粒、大图仍自然撞上限，
 * 图与卡片、标签看起来是同一种尘。
 */
private const val DustCellSizeDp = 2f

/** 再小的内容也至少有几粒可散，不至于网格退化为一两格 */
private const val MinParticles = 10

/**
 * 一个 Canvas 上要铺的粒子上限。
 *
 * Telegram 走 GPU transform feedback 点精灵，按设备性能档给 3 / 6 / 12 万粒；
 * 这里每粒要占 6 个顶点（位置 + 贴图坐标 + 顶点色）并由 CPU 填缓冲，
 * 收到 1.6 万粒：头图上单粒约 7.6px，尘化观感仍是细沙，但一帧只提交两次批绘制。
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
