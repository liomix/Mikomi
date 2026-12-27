package com.liomix.mikomi.core.network.di

import com.liomix.mikomi.core.network.mikomi.client.MikomiApi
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
 * 两个接口都是运营配置 JSON（`carousel.json` / `search_hot.json`）：体积极小但要求**改完即生效**，
 * 所以直接走规范源（GitHub Pages），不挂镜像拦截器 —— 镜像/CDN 回源有缓存，
 * 之前轮播改了 JSON 推上去，设备经镜像拿到的仍是旧配置；镜像只留给 Coil 加载的大体积图片素材。
 * 复用 [NetworkBaseModule] 的共享 OkHttpClient / Json。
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
    ): MikomiApi = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(baseClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(MikomiApi::class.java)
}
