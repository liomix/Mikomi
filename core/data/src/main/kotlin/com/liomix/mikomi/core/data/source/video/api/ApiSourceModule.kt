package com.liomix.mikomi.core.data.source.video.api

import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds

/**
 * API 源的内置实现收集点：当前还没有落地服务，这里声明空集合；
 * 以后每接一个服务，在对应 `XxxApiSource` 所在的 Module 里用 @IntoSet 绑定即可。
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ApiSourceModule {

    @Multibinds
    abstract fun apiSources(): Set<ApiSource>
}
