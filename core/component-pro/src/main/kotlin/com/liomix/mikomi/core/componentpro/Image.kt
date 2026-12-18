package com.liomix.mikomi.core.componentpro

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage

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
 * @param contentDescription 读屏描述；旁边已有标题时传 null，避免重复朗读
 */
@Composable
fun Image(
    model: Any?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
) {
    AsyncImage(
        model = model,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
    )
}
