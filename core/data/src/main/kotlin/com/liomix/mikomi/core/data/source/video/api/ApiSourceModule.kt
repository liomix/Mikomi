package com.liomix.mikomi.core.data.source.video.api

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dagger.multibindings.Multibinds

/**
 * API 源的内置实现收集点：每接一个服务，在这里用 `@IntoSet` 绑定一份实现，
 * 源存储会按 `ApiSource` 的 `sourceId / name / baseUrl` 自动播种成内置 API 源。
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ApiSourceModule {

    @Multibinds
    abstract fun apiSources(): Set<ApiSource>

    @Binds
    @IntoSet
    abstract fun bindCycdm(impl: CycdmApiSource): ApiSource

    @Binds
    @IntoSet
    abstract fun bindGirigiri(impl: GirigiriApiSource): ApiSource

    @Binds
    @IntoSet
    abstract fun bindKvms(impl: KvmsApiSource): ApiSource
}
