package com.liomix.mikomi.core.network.di

import com.liomix.mikomi.core.network.mikomi.client.MikomiApi
import com.liomix.mikomi.core.network.mirror.MirrorInterceptor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * Mikomi 自有静态资源的网络装配：只负责 [MikomiApi]。
 *
 * 资源托管在 GitHub Pages（公开只读、无鉴权），复用 [NetworkBaseModule] 的共享
 * OkHttpClient / Json，并挂上 [MirrorInterceptor]：先走默认镜像，失败自动回源；
 * 不与其他 Retrofit 绑定混在一起。
 */
@Module
@InstallIn(SingletonComponent::class)
object MikomiNetworkModule {

    /** 必须带结尾斜杠：Retrofit 会以它为基准拼接 `@GET` 路径 */
    private const val BASE_URL = "https://liomix.github.io/Mikomi-Res/"

    @Provides
    @Singleton
    fun provideMikomiApi(
        baseClient: OkHttpClient,
        json: Json,
        mirrorInterceptor: MirrorInterceptor,
    ): MikomiApi {
        // 派生 client 再加镜像拦截器：共享的 baseClient 不挂轮播专用规则
        val client = baseClient.newBuilder()
            .addInterceptor(mirrorInterceptor)
            .build()
        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(MikomiApi::class.java)
    }
}
