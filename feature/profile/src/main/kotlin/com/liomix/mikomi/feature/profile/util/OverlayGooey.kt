package com.liomix.mikomi.feature.profile.util

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 融合效果的共享常量与公式，全部取自 Telegram 13.4.6 `ProfileGooeyView.GPUImpl`。
 *
 * - [FactorMult]：高性能机 `factor = 1`，中端机 Telegram 用 1.5；这里按高端路径复刻
 * - [IntensityPx]：`setIntensity(15f)` 的模糊半径（px；节点内被 1/gooScale 缩小后再放大）
 * - 阈值矩阵：`A' = 51 * A - 51 * 125`，即 alpha 过 125/255（约 0.49）就完全保留，否则归零
 */
internal object OverlayGooeyDefaults {
    const val FactorMult = 1f
    const val IntensityPx = 15f

    /** 整个效果节点被缩小录制、再放大绘制的倍数：`2 + factorMult` */
    const val ScaleFactor = 2f + FactorMult

    /** 头像在 goo 阶段的模糊强度：进度 0.2→0.7 从 0 升到 0.75，之后保持 */
    fun blurIntensity(progress: Float): Float =
        ((progress.coerceIn(0.2f, 0.7f) - 0.2f) / 0.5f).coerceAtMost(0.75f)

    /**
     * Telegram 的 `1 - ilerp(p, 0.5, 1)` **原值（不夹取）**：`AndroidUtilities.ilerp` 不做 clamp，
     * p < 0.5 时为负，所以头像存在度会大于 1。源码正是靠这个「超 1」把
     * `imageAlpha * 3/4` 顶到 255——p ≤ 1/3 阶段不叠黑色剪影，头像保持原亮度。
     */
    fun rawAvatarPresence(progress: Float): Float = 1f - ilerp(progress, 0.5f, 1f)

    /** 夹到 [0,1] 的展示进度，仅低版本回退的透明度过渡使用 */
    fun avatarPresence(progress: Float): Float = rawAvatarPresence(progress).coerceIn(0f, 1f)

    /** 黑色剪影与模糊层叠出来后，头像实际按 3/4 透明度压在上面（`imageAlpha * 3 / 4`） */
    const val AvatarOverlayAlpha = 0.75f

    fun lerp(start: Float, stop: Float, fraction: Float): Float =
        start + (stop - start) * fraction

    /** Telegram 五参数 `lerp(a, b, c, middle, f)`：前半段 a→b，后半段 b→c */
    fun lerp(start: Float, mid: Float, end: Float, middle: Float, fraction: Float): Float =
        if (fraction < middle) {
            lerp(start, mid, fraction / middle)
        } else {
            lerp(mid, end, (fraction - middle) / (1f - middle))
        }

    /** 与 `AndroidUtilities.ilerp` 一致：**不 clamp** */
    fun ilerp(value: Float, start: Float, stop: Float): Float =
        (value - start) / (stop - start)
}

/**
 * Telegram 13.4.6 `ProfileGooeyView.GPUImpl.draw()` 的逐行移植（RenderNode 版）。
 *
 * 与上一版只画剪影不同，这里把**头像位图也录进 node**，完整走一遍源码管线：
 * 1. `node`：圆形裁切 + CenterCrop 画头像；
 * 2. `blurNode`：`node` 缩到 `1/blurScale` 后用 RenderEffect 模糊；
 * 3. `effectNode`：头像剪影（SRC_IN 黑）+ 顶部三角 + 半透明头像；
 * 4. `notchNode`：挖孔圆 + 尾巴三角；
 * 5. 两者的输出先套「放大 3× + 15px 模糊 + 0.49 阈值」得到液态轮廓；
 * 6. 再叠一层模糊头像的黑色剪影（SRC_IN），最后把模糊头像按 `imageAlpha * 3/4`
 *    盖上去——头像的磨砂、压暗、硬边和吞进挖孔全部在这一步产生。
 */
@RequiresApi(Build.VERSION_CODES.S)
internal class OverlayGooeyRenderer {
    private val node = RenderNode("profile-goo-avatar")
    private val blurNode = RenderNode("profile-goo-blur")
    private val effectNode = RenderNode("profile-goo-effect")
    private val notchNode = RenderNode("profile-goo-notch")

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val blackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK }
    private val blackSrcInPaint = Paint().apply {
        color = android.graphics.Color.BLACK
        blendMode = BlendMode.SRC_IN
    }
    private val thresholdPaint = Paint().apply {
        colorFilter = ColorMatrixColorFilter(
            ColorMatrix(
                floatArrayOf(
                    1f, 0f, 0f, 0f, 0f,
                    0f, 1f, 0f, 0f, 0f,
                    0f, 0f, 1f, 0f, 0f,
                    0f, 0f, 0f, 51f, 51f * -125f,
                ),
            ),
        )
    }

    private val shapePath = Path()
    private val clipPath = Path()
    private val srcRect = Rect()
    private val dstRect = Rect()
    private val avatarRect = RectF()
    private val notchRect = RectF()
    private val whole = RectF()
    private val layerBounds = RectF()
    private val drawRect = RectF()

    private var lastBlurIntensity = Float.NaN

    init {
        val blur = RenderEffect.createBlurEffect(
            OverlayGooeyDefaults.IntensityPx,
            OverlayGooeyDefaults.IntensityPx,
            Shader.TileMode.CLAMP,
        )
        effectNode.setRenderEffect(blur)
        notchNode.setRenderEffect(blur)
    }

    /**
     * @param density 用于把 7dp 换算成 px
     * @param avatarBitmap 资料页头像位图（与 Compose 层 `painterResource` 是同一张图）
     * @param notchBounds 挖孔矩形（Telegram `notchInfo.bounds`，参与取景与裁剪）
     */
    fun draw(
        canvas: Canvas,
        density: Float,
        screenWidth: Int,
        screenHeight: Int,
        avatarCenter: Offset,
        avatarRadius: Float,
        notchCenter: Offset,
        notchRadius: Float,
        notchBounds: RectF,
        progress: Float,
        avatarBitmap: Bitmap,
    ) {
        val gooScale = OverlayGooeyDefaults.ScaleFactor
        val factorMult = OverlayGooeyDefaults.FactorMult
        val intensity = OverlayGooeyDefaults.IntensityPx
        val blurIntensity = OverlayGooeyDefaults.blurIntensity(progress)
        val imageAlphaNoClamp = ((OverlayGooeyDefaults.rawAvatarPresence(progress)) * 255f).toInt()
        val imageAlpha = imageAlphaNoClamp.coerceIn(0, 255)
        // h：尾巴三角高度，0.5 处峰值 7dp * gooScale（净高约 21dp）
        val h = OverlayGooeyDefaults.lerp(0f, 7f * density * gooScale, 0f, 0.5f, progress)
        val blurScaleFactor =
            factorMult / 4f + 1f + blurIntensity * 0.5f * factorMult + (factorMult - 1f) * 2f

        // wholeOptimized = (头像矩形 ∪ 挖孔矩形) 外扩 20dp，裁回屏幕，顶边贴 0
        avatarRect.set(
            avatarCenter.x - avatarRadius,
            avatarCenter.y - avatarRadius,
            avatarCenter.x + avatarRadius,
            avatarCenter.y + avatarRadius,
        )
        notchRect.set(notchBounds)
        whole.set(avatarRect)
        whole.union(notchRect)
        whole.inset(-20f * density, -20f * density)
        whole.intersect(0f, 0f, screenWidth.toFloat(), screenHeight.toFloat())
        whole.top = 0f

        val left = whole.left
        val top = whole.top
        val width = ceil(whole.width()).toInt()
        val height = ceil(whole.height()).toInt()
        if (width <= 0 || height <= 0) return

        // 之后 whole 表示局部画布（0,0,width,height），与 Telegram 里 reset 的 wholeOptimized 一致
        whole.set(0f, 0f, width.toFloat(), height.toFloat())
        layerBounds.set(0f, 0f, width.toFloat(), height.toFloat())

        node.setPosition(0, 0, width, height)
        blurNode.setPosition(0, 0, width, height)
        effectNode.setPosition(0, 0, width, height)
        notchNode.setPosition(0, 0, width, height)

        // 1. node：圆形裁切 + CenterCrop 画头像（= Telegram super.draw 里的 avatarImage）
        val nodeCanvas = node.beginRecording()
        nodeCanvas.translate(-left, -top)
        clipPath.rewind()
        clipPath.addCircle(avatarRect.centerX(), avatarRect.centerY(), avatarRadius, Path.Direction.CW)
        nodeCanvas.save()
        nodeCanvas.clipPath(clipPath)
        drawAvatarBitmap(nodeCanvas, avatarBitmap, avatarRect)
        nodeCanvas.restore()
        node.endRecording()

        // 2. blurNode：node 缩到 1/blurScale 后模糊（绘制时再放大回去，等效半径 × blurScale）
        updateBlurEffect(blurIntensity * intensity / factorMult)
        val blurCanvas = blurNode.beginRecording()
        blurCanvas.scale(1f / blurScaleFactor, 1f / blurScaleFactor)
        blurCanvas.drawRenderNode(node)
        blurNode.endRecording()

        // 3. effectNode：后半段才有的头像剪影（node + 黑 SRC_IN）、顶部三角、半透明头像
        val effectCanvas = effectNode.beginRecording()
        effectCanvas.scale(1f / gooScale, 1f / gooScale, 0f, 0f)
        if (imageAlpha < 255) {
            effectCanvas.saveLayer(whole, null)
            effectCanvas.drawRenderNode(node)
            effectCanvas.drawRect(whole, blackSrcInPaint)
            effectCanvas.restore()
        }
        val cx = avatarRect.centerX() - left
        val cy = avatarRect.centerY() - top
        shapePath.rewind()
        shapePath.moveTo(cx - avatarRadius, cy - (cos(Math.PI / 4.0).toFloat() * avatarRadius))
        shapePath.lineTo(cx, cy - avatarRadius - h * 0.25f)
        shapePath.lineTo(cx + avatarRadius, cy - (cos(Math.PI / 4.0).toFloat() * avatarRadius))
        shapePath.close()
        effectCanvas.drawPath(shapePath, blackPaint)
        if (imageAlpha > 0) {
            if (imageAlpha != 255) {
                effectCanvas.saveLayerAlpha(whole, imageAlpha)
            }
            effectCanvas.drawRenderNode(node)
            if (imageAlpha != 255) {
                effectCanvas.restore()
            }
        }
        effectNode.endRecording()

        // 4. notchNode：挖孔圆 + 向下尾巴三角
        val notchCanvas = notchNode.beginRecording()
        notchCanvas.scale(1f / gooScale, 1f / gooScale, 0f, 0f)
        notchCanvas.translate(-left, -top)
        notchCanvas.drawCircle(notchCenter.x, notchCenter.y, notchRadius, blackPaint)
        shapePath.rewind()
        shapePath.moveTo(notchCenter.x - h / 2f, notchCenter.y)
        shapePath.lineTo(notchCenter.x, notchCenter.y + notchRadius + h)
        shapePath.lineTo(notchCenter.x + h / 2f, notchCenter.y)
        shapePath.close()
        notchCanvas.drawPath(shapePath, blackPaint)
        notchNode.endRecording()

        // 5. 合并绘制：放大 gooScale + 阈值层（先挖孔后头像），与 GPUImpl 顺序一致
        drawRect.set(whole)
        canvas.save()
        canvas.translate(left, top)
        canvas.clipRect(drawRect)
        canvas.saveLayer(layerBounds, thresholdPaint)
        canvas.scale(gooScale, gooScale)
        canvas.drawRenderNode(notchNode)
        canvas.drawRenderNode(effectNode)
        canvas.restore()

        // 6. 模糊头像的黑色剪影（SRC_IN）+ 模糊头像按 imageAlpha * 3 / 4 盖上去
        val blurImageAlpha = (imageAlphaNoClamp * 3 / 4).coerceIn(0, 255)
        if (blurImageAlpha < 255) {
            canvas.saveLayer(layerBounds, null)
            drawBlurredAvatar(canvas, blurIntensity, blurScaleFactor)
            canvas.drawRect(drawRect, blackSrcInPaint)
            canvas.restore()
        }
        if (blurImageAlpha > 0) {
            if (blurImageAlpha != 255) {
                canvas.saveLayerAlpha(layerBounds, blurImageAlpha)
            }
            drawBlurredAvatar(canvas, blurIntensity, blurScaleFactor)
            if (blurImageAlpha != 255) {
                canvas.restore()
            }
        }
        canvas.restore()
    }

    private fun drawBlurredAvatar(canvas: Canvas, blurIntensity: Float, blurScaleFactor: Float) {
        if (blurIntensity != 0f) {
            canvas.saveLayer(layerBounds, thresholdPaint)
            canvas.scale(blurScaleFactor, blurScaleFactor)
            canvas.drawRenderNode(blurNode)
            canvas.restore()
        } else {
            canvas.drawRenderNode(node)
        }
    }

    private fun updateBlurEffect(radius: Float) {
        if (radius <= 0f) {
            if (!lastBlurIntensity.isNaN() && lastBlurIntensity != 0f) {
                blurNode.setRenderEffect(null)
            }
            lastBlurIntensity = 0f
            return
        }
        if (radius == lastBlurIntensity) return
        lastBlurIntensity = radius
        blurNode.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.DECAL))
    }

    /** CenterCrop：按目标正方形取源图中心最大正方形，等价 Compose `ContentScale.Crop` */
    private fun drawAvatarBitmap(canvas: Canvas, bitmap: Bitmap, dst: RectF) {
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        val scale = max(dst.width() / bw, dst.height() / bh)
        val sw = dst.width() / scale
        val sh = dst.height() / scale
        val sx = (bw - sw) / 2f
        val sy = (bh - sh) / 2f
        srcRect.set(
            sx.roundToInt(),
            sy.roundToInt(),
            (sx + sw).roundToInt(),
            (sy + sh).roundToInt(),
        )
        dstRect.set(
            dst.left.roundToInt(),
            dst.top.roundToInt(),
            dst.right.roundToInt(),
            dst.bottom.roundToInt(),
        )
        canvas.drawBitmap(bitmap, srcRect, dstRect, bitmapPaint)
    }
}

/**
 * 低版本（< Android 12）没有 RenderEffect 时的手画近似：黑圆 + 收腰贝塞尔桥。
 * 形状不如阈值模糊自然，但保证旧机上仍有「头像融进挖孔」的过渡。
 */
internal fun DrawScope.drawGooeyFallback(
    notchCenter: Offset,
    notchRadius: Float,
    avatarCenter: Offset,
    avatarRadius: Float,
    progress: Float,
    connectGap: Float,
    density: Float,
    imageAlpha: Float,
) {
    drawCircle(Color.Black, radius = notchRadius, center = notchCenter)
    if (imageAlpha < 1f) {
        drawCircle(Color.Black, radius = avatarRadius, center = avatarCenter)
    }
    val gap = (avatarCenter.y - avatarRadius) - (notchCenter.y + notchRadius)
    if (gap >= connectGap || avatarCenter.y <= notchCenter.y) {
        val h = OverlayGooeyDefaults.lerp(0f, 7f * density, 0f, 0.5f, progress)
        if (h > 0f) {
            val path = ComposePath().apply {
                moveTo(notchCenter.x - h / 2f, notchCenter.y)
                lineTo(notchCenter.x, notchCenter.y + notchRadius + h)
                lineTo(notchCenter.x + h / 2f, notchCenter.y)
                close()
            }
            drawPath(path, Color.Black)
        }
        return
    }

    val appear = ((connectGap - gap) / (connectGap * 0.5f)).coerceIn(0f, 1f)
    if (appear <= 0f) return
    val halfNotch = notchRadius * 0.9f
    val halfAvatar = avatarRadius * 0.56f
    val yNotch = notchCenter.y + sqrt((notchRadius * notchRadius - halfNotch * halfNotch).coerceAtLeast(0f))
    val yAvatar = avatarCenter.y - sqrt((avatarRadius * avatarRadius - halfAvatar * halfAvatar).coerceAtLeast(0f))
    if (yAvatar <= yNotch) return

    val height = yAvatar - yNotch
    val cx = avatarCenter.x
    val path = ComposePath().apply {
        moveTo(cx - halfNotch, yNotch)
        cubicTo(
            cx - halfNotch * 0.62f, yNotch + height * 0.35f,
            cx - halfAvatar * 0.66f, yAvatar - height * 0.35f,
            cx - halfAvatar, yAvatar,
        )
        lineTo(cx + halfAvatar, yAvatar)
        cubicTo(
            cx + halfAvatar * 0.66f, yAvatar - height * 0.35f,
            cx + halfNotch * 0.62f, yNotch + height * 0.35f,
            cx + halfNotch, yNotch,
        )
        close()
    }
    drawPath(path, Color.Black, alpha = appear)
}
