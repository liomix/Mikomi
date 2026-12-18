package com.liomix.mikomi.core.network.di

import com.liomix.mikomi.core.network.BuildConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor

/**
 * 网络层的共享底座：Json 与 OkHttpClient。
 *
 * 这里不绑定任何具体 API 的 Retrofit —— 每个数据源在自己的 Module 里用这份 client/json
 * 搭自己的 Retrofit（baseUrl、User-Agent、鉴权各自管），避免多数据源时出现两个 Retrofit 争一个绑定。
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkBaseModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                level = if (BuildConfig.DEBUG) {
                    HttpLoggingInterceptor.Level.BASIC
                } else {
                    HttpLoggingInterceptor.Level.NONE
                }
            },
        )
        .build()
}
