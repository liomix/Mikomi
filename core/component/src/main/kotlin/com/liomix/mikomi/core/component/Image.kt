package com.liomix.mikomi.core.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage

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
 * @param onLoadStateChange 加载状态变化回调；需要「图片到位才撤骨架/占位」的组件用它，
 *   不传时与原来的纯展示行为一致
 */
@Composable
fun Image(
    model: Any?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
    onLoadStateChange: ((ImageLoadState) -> Unit)? = null,
) {
    AsyncImage(
        model = model,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
        onLoading = { onLoadStateChange?.invoke(ImageLoadState.Loading) },
        onSuccess = { onLoadStateChange?.invoke(ImageLoadState.Success) },
        onError = { onLoadStateChange?.invoke(ImageLoadState.Error) },
    )
}
