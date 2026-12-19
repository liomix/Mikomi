package com.liomix.mikomi.core.network.di

import com.liomix.mikomi.core.network.bangumi.client.BangumiApi
import com.liomix.mikomi.core.network.bangumi.client.BangumiTrendApi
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
 * Bangumi 数据源的网络装配：两个接口域名（v0 `api.bgm.tv`、Next `next.bgm.tv`）
 * 各自一个 Retrofit，User-Agent 与 OkHttpClient 派生规则共用；共享的 Json 从 [NetworkBaseModule] 来。
 */
@Module
@InstallIn(SingletonComponent::class)
object BangumiNetworkModule {

    private const val BASE_URL = "https://api.bgm.tv/"
    private const val TREND_BASE_URL = "https://next.bgm.tv/"

    /**
     * Bangumi 官方要求请求带可识别的 User-Agent（见 api 文档《关于 User Agent》）；
     * 用 `client.newBuilder()` 派生，不污染共享 client。
     */
    private const val USER_AGENT = "Mikomi/1.0 (Android)"

    @Provides
    @Singleton
    fun provideBangumiApi(baseClient: OkHttpClient, json: Json): BangumiApi =
        createRetrofit(BASE_URL, baseClient, json).create(BangumiApi::class.java)

    @Provides
    @Singleton
    fun provideBangumiTrendApi(baseClient: OkHttpClient, json: Json): BangumiTrendApi =
        createRetrofit(TREND_BASE_URL, baseClient, json).create(BangumiTrendApi::class.java)

    private fun createRetrofit(
        baseUrl: String,
        baseClient: OkHttpClient,
        json: Json,
    ): Retrofit {
        val client = baseClient.newBuilder()
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", USER_AGENT)
                    .build()
                chain.proceed(request)
            }
            .build()

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }
}
