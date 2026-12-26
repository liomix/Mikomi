package com.liomix.mikomi.core.component

import android.graphics.Bitmap
import android.graphics.Color
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.SuccessResult
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlin.math.roundToInt
import kotlinx.coroutines.withContext

/** alpha 低于该值的像素视为完全透明：过滤导出时残留的极淡边缘，避免裁边不准 */
private const val TrimAlphaThreshold = 16

/** 裁边结果按素材地址记住最近几份，列表来回滚不重复解码扫描 */
private const val TrimmedCacheCapacity = 8

/** 裁掉透明边后的素材：位图 + 可见内容在其中的像素矩形 */
private class TrimmedContent(
    val image: ImageBitmap,
    val source: IntRect,
)

private object TrimmedImageCache {
    private val cache = LruCache<String, TrimmedContent>(TrimmedCacheCapacity)

    fun get(key: String): TrimmedContent? = cache.get(key)

    fun put(key: String, value: TrimmedContent) {
        cache.put(key, value)
    }
}

/**
 * 透明底素材图（艺术字 / Logo）：裁掉四周透明留白后再按「可见内容高度」绘制。
 *
 * 不同素材导出时的透明边宽窄经常不一致（同样的画布，内容有的靠左有的居中），
 * 直接摆原图会导致可见内容离容器左边的距离各不相同；这里以**可见内容的左缘**为起点、
 * 垂直居中，并由 [height] 统一可见内容的高度，多个素材并排时基线一致。
 *
 * 宽度随可见内容的宽高比自动计算，超过可用宽度时等比收窄；没有透明通道（整图不透明）
 * 的素材等同于普通整图缩放。图片未加载完成或加载失败时不占位（调用方背景仍在）。
 *
 * @param model 图片地址（Coil 模型，如 URL）
 * @param contentDescription 读屏描述；旁边已有标题时可传 null
 * @param height 可见内容（裁边后）的显示高度
 * @param modifier 定位修饰符（如在卡片里用 `align(CenterStart)` 与左内边距）
 */
@Composable
fun TrimmedImage(
    model: Any?,
    contentDescription: String?,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val content = rememberTrimmedContent(model) ?: return
    val density = LocalDensity.current
    val descriptionModifier = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }

    BoxWithConstraints(modifier = modifier.then(descriptionModifier)) {
        val aspect = content.source.width.toFloat() / content.source.height.toFloat()
        val heightPx = with(density) { height.toPx() }
        val naturalWidth = heightPx * aspect
        // 画面太宽时按可用宽度收窄，保持比例、不溢出父容器
        val availableWidth = if (constraints.hasBoundedWidth) constraints.maxWidth.toFloat() else Float.MAX_VALUE
        val targetWidth = naturalWidth.coerceAtMost(availableWidth)
        val targetHeight = targetWidth / aspect

        Canvas(
            modifier = Modifier.size(
                width = with(density) { targetWidth.toDp() },
                height = with(density) { targetHeight.toDp() },
            ),
        ) {
            drawImage(
                image = content.image,
                // 只采样可见内容那一块，透明留白不参与排版
                srcOffset = IntOffset(content.source.left, content.source.top),
                srcSize = IntSize(content.source.width, content.source.height),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                filterQuality = FilterQuality.High,
            )
        }
    }
}

@Composable
private fun rememberTrimmedContent(model: Any?): TrimmedContent? {
    if (model == null) return null
    val context = LocalContext.current
    val key = model.toString()
    // 状态按 key 重建：两张素材来回切换时不会把上一张的位图留在同一个 remember 槽里
    var content by remember(key) { mutableStateOf(TrimmedImageCache.get(key)) }
    LaunchedEffect(key) {
        if (content != null) return@LaunchedEffect
        val request = ImageRequest.Builder(context)
            .data(model)
            // 要读像素找透明边，必须拿软件位图（硬件位图不能 getPixels）
            .allowHardware(false)
            .build()
        val result = runCatching { SingletonImageLoader.get(context).execute(request) }
            .getOrNull() as? SuccessResult ?: return@LaunchedEffect
        val loaded = withContext(Dispatchers.Default) {
            val bitmap = result.image.toBitmap()
            val source = contentBounds(bitmap) ?: IntRect(0, 0, bitmap.width, bitmap.height)
            TrimmedContent(image = bitmap.asImageBitmap(), source = source)
        }
        TrimmedImageCache.put(key, loaded)
        content = loaded
    }
    return content
}

/**
 * 扫描 alpha 通道找出可见内容的外接矩形；全透明或空图返回 null。
 *
 * 逐行读像素（一次一行，避免整张图拉一个大数组），阈值见 [TrimAlphaThreshold]。
 */
private fun contentBounds(bitmap: Bitmap): IntRect? {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return null
    val row = IntArray(width)
    var left = width
    var top = -1
    var right = -1
    var bottom = -1
    for (y in 0 until height) {
        bitmap.getPixels(row, 0, width, 0, y, width, 1)
        var rowLeft = -1
        var rowRight = -1
        for (x in 0 until width) {
            if (Color.alpha(row[x]) > TrimAlphaThreshold) {
                rowLeft = x
                break
            }
        }
        if (rowLeft < 0) continue
        for (x in width - 1 downTo rowLeft) {
            if (Color.alpha(row[x]) > TrimAlphaThreshold) {
                rowRight = x
                break
            }
        }
        if (top < 0) top = y
        bottom = y
        if (rowLeft < left) left = rowLeft
        if (rowRight > right) right = rowRight
    }
    if (top < 0 || right < left) return null
    return IntRect(left, top, right + 1, bottom + 1)
}
