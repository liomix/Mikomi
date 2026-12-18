package com.liomix.mikomi.core.media.image

import android.content.Context
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.liomix.mikomi.core.network.mirror.MirrorInterceptor
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/** 内存缓存上限：可用内存的 25%，够覆盖首屏与相邻页的封面，又不跟列表抢内存 */
private const val MEMORY_CACHE_FRACTION = 0.25

/** 磁盘缓存上限：64MB，按单张封面约 100–300KB 算可留住数百张最近看过的图 */
private const val DISK_CACHE_MAX_BYTES = 64L * 1024 * 1024

private const val DISK_CACHE_DIR = "image_cache"
private const val CONNECT_TIMEOUT_SECONDS = 15L
private const val READ_TIMEOUT_SECONDS = 30L

/**
 * 图片加载基础设施：装配全应用唯一的 Coil [ImageLoader]。
 *
 * - **Fetcher**：OkHttp 网络抓取（独立客户端，超时与接口请求同档，不挂接口的日志拦截器）；
 *   挂 [MirrorInterceptor] 后，规范域名图片会先走最快镜像，失败自动回源，Coil 缓存 key 仍是规范 URL；
 * - **内存缓存**：按可用内存比例，列表快速上下滚时热图不再重新解码；
 * - **磁盘缓存**：缓存目录在 `cacheDir/image_cache`，冷启动与离线回看都走它。
 *
 * 具体生命周期（单例）由 `ImageModule` 持有；Compose 组件统一用 `core:component-pro` 的 `Image`，
 * 不直接碰这里的配置。
 */
internal fun createImageLoader(
    context: Context,
    mirrorInterceptor: MirrorInterceptor,
): ImageLoader {
    val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .addInterceptor(mirrorInterceptor)
        .build()

    return ImageLoader.Builder(context)
        .components {
            add(OkHttpNetworkFetcherFactory(callFactory = { okHttpClient }))
        }
        .memoryCache {
            MemoryCache.Builder()
                .maxSizePercent(context, MEMORY_CACHE_FRACTION)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(context.cacheDir.resolve(DISK_CACHE_DIR))
                .maxSizeBytes(DISK_CACHE_MAX_BYTES)
                .build()
        }
        .build()
}
