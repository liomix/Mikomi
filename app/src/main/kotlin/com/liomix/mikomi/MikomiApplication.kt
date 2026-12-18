package com.liomix.mikomi

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * 把 `core:media` 装配的单例 [ImageLoader] 接到 Coil 的单例入口：
 * 页面统一用 `component-pro` 的 `Image`，背后拿到的是同一套 OkHttp Fetcher 与内存/磁盘缓存。
 */
@HiltAndroidApp
class MikomiApplication : Application(), SingletonImageLoader.Factory {

    @Inject
    lateinit var imageLoader: ImageLoader

    override fun newImageLoader(context: Context): ImageLoader = imageLoader
}
