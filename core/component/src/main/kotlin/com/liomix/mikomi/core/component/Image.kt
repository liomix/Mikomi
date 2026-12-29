package com.liomix.mikomi.core.component

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.rememberAsyncImagePainter
import coil3.memory.MemoryCache
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * 图片加载状态：只在调用方传了 [Image] 的 `onLoadStateChange` 时回调。
 *
 * 三种状态对应「占位 / 骨架」需要的三件事：还在取图、已经可用、失败退回占位底。
 */
enum class ImageLoadState {
    /** 正在取图 / 解码 */
    Loading,

    /** 加载成功，画面已经可用 */
    Success,

    /** 加载或解码失败 */
    Error,
}

/**
 * 同步查询图片 URL 是否已在 Coil 内存缓存：已缓存的封面在另一个页面重新出现时可直接跳过骨架，
 * 以图片加载层自身缓存为唯一事实源；非字符串模型或缓存淘汰后按未命中处理。
 */
@Composable
fun rememberImageCached(model: Any?): Boolean {
    val context = LocalContext.current
    return remember(model) {
        val url = model as? String ?: return@remember false
        SingletonImageLoader.get(context).memoryCache?.get(MemoryCache.Key(url)) != null
    }
}

/**
 * 图片的统一入口：网络图、本地资源 id 都从这里进（Coil `AsyncImage`）。
 *
 * 全应用共用 `core:media` 装配的单例 ImageLoader（OkHttp Fetcher + 内存/磁盘缓存），
 * 页面不再直接依赖 Coil，换加载库或调缓存只改 media 与这一个组件。
 *
 * 尺寸交给 [modifier] 决定（`size` / `aspectRatio` / `fillMaxWidth`）：Coil 按布局约束解码，
 * 不在组合里自己算像素；默认 `Crop`，头像、封面、缩略图都按「铺满裁切」用。
 *
 * @param model 图片地址（URL / 资源 id / 文件等 Coil 模型），null 时为空
 * @param modifier 决定图片尺寸与位置
 * @param contentDescription 读屏描述；旁边已有标题时传 null，避免重复朗读
 * @param contentScale 缩放裁剪方式，默认 `Crop`
 * @param alignment 裁剪 / 留白时的对齐位置：宽幅横图放进竖容器、人物在一侧时用 `CenterEnd`
 *   让裁切窗口贴右，默认居中
 * @param onLoadStateChange 加载状态变化回调；需要「图片到位才撤骨架/占位」的组件用它，
 *   不传时与原来的纯展示行为一致
 */
@Composable
fun Image(
    model: Any?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    onLoadStateChange: ((ImageLoadState) -> Unit)? = null,
) {
    AsyncImage(
        model = model,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
        alignment = alignment,
        onLoading = { onLoadStateChange?.invoke(ImageLoadState.Loading) },
        onSuccess = { onLoadStateChange?.invoke(ImageLoadState.Success) },
        onError = { onLoadStateChange?.invoke(ImageLoadState.Error) },
    )
}

/** 预取的并发上限：后台备料只占两条解码通道，给当前可见卡片和首轮滑动留出余量 */
private const val ImagePrefetchConcurrency = 2

/**
 * 提前把一组图片按目标显示尺寸预取进内存缓存，不显示任何东西、不改动 UI。
 *
 * 与 [Image] 用同一个单例 ImageLoader；[widthPx] / [heightPx] 必须是 [Image] 实际拿到的
 * 布局约束像素尺寸 —— Coil 内存缓存按「数据 + 目标尺寸」分键，尺寸差一像素都命中不了，
 * 所以调用方要从卡片真实测量到的尺寸传进来，而不是自己估一个档位。
 *
 * @param context 任意 Context（取全局单例 ImageLoader）
 * @param models Coil 模型列表（URL / 资源 id 等），空项忽略
 * @param widthPx 目标显示宽（px）
 * @param heightPx 目标显示高（px）
 */
suspend fun prefetchImages(
    context: Context,
    models: List<Any?>,
    widthPx: Int,
    heightPx: Int,
) {
    if (widthPx <= 0 || heightPx <= 0 || models.isEmpty()) return
    val loader = SingletonImageLoader.get(context)
    val permits = Semaphore(ImagePrefetchConcurrency)
    coroutineScope {
        models.filterNotNull().forEach { model ->
            val request = ImageRequest.Builder(context)
                .data(model)
                .size(widthPx, heightPx)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
            launch { permits.withPermit { loader.execute(request) } }
        }
    }
}

/**
 * 取一份图像绘制对象：同一张图要在多处绘制（如详情封面 + 头部模糊背景）时，
 * 只向 ImageLoader 发一次请求，两边共用同一个 [Painter]。
 */
@Composable
fun rememberImagePainter(model: Any?): Painter =
    rememberAsyncImagePainter(model = model)

/**
 * [Image] 的 [Painter] 入口：配合 [rememberImagePainter] 复用同一份加载结果，
 * 尺寸、内容描述与缩放规则同 URL 入口一致。
 */
@Composable
fun Image(
    painter: Painter,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
) {
    androidx.compose.foundation.Image(
        painter = painter,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
        alignment = alignment,
    )
}
