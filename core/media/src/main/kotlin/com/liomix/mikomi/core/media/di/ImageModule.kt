package com.liomix.mikomi.core.media.di

import android.content.Context
import coil3.ImageLoader
import com.liomix.mikomi.core.media.image.createImageLoader
import com.liomix.mikomi.core.network.mirror.MirrorInterceptor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 图片加载的 DI：Coil ImageLoader、OkHttp Fetcher、内存/磁盘缓存都在这一层装配，
 * 全应用共用同一个实例（由 `MikomiApplication` 接到 Coil 的单例入口）。
 */
@Module
@InstallIn(SingletonComponent::class)
object ImageModule {

    @Provides
    @Singleton
    fun provideImageLoader(
        @ApplicationContext context: Context,
        mirrorInterceptor: MirrorInterceptor,
    ): ImageLoader = createImageLoader(context, mirrorInterceptor)
}
