package com.liomix.mikomi.core.network.di

import com.liomix.mikomi.core.network.mirror.MirrorInterceptor
import com.liomix.mikomi.core.network.mirror.ResourceMirrorDefaults
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 加速镜像的 DI：全应用共用一个 [MirrorInterceptor]。
 *
 * 以后切换默认镜像或让镜像列表来自 DataStore / 远程配置，只改这里的提供逻辑；
 * 网络 JSON 与图片加载都注入同一个实例。
 */
@Module
@InstallIn(SingletonComponent::class)
object MirrorModule {

    @Provides
    @Singleton
    fun provideMirrorInterceptor(): MirrorInterceptor =
        MirrorInterceptor(ResourceMirrorDefaults.all)
}
