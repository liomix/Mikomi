package com.liomix.mikomi.core.network.di

import android.util.Base64
import com.liomix.mikomi.core.network.BuildConfig
import com.liomix.mikomi.core.network.danmaku.client.DanDanPlayApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.security.MessageDigest
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * 弹幕站（弹弹play 开放弹幕网络）的网络装配：只负责 [DanDanPlayApi]。
 *
 * 弹幕站要求请求带可识别的 User-Agent；配置了应用凭证时再追加
 * `X-AppId` / `X-Timestamp` / `X-Signature` 签名头，签名按每次请求现算时间戳，
 * 保证重试或长时间停留后签名不过期。凭证经 Gradle 属性
 * `MIKOMI_DANDANPLAY_APP_ID` / `MIKOMI_DANDANPLAY_APP_SECRET` 注入，未配置时匿名调用。
 * 复用 [NetworkBaseModule] 的共享 OkHttpClient / Json，不污染其他数据源。
 */
@Module
@InstallIn(SingletonComponent::class)
object DanmakuNetworkModule {

    /** 必须带结尾斜杠：Retrofit 会以它为基准拼接 `@GET` 路径 */
    private const val BASE_URL = "https://api.dandanplay.net/"

    private const val USER_AGENT = "Mikomi/1.0 (Android)"

    @Provides
    @Singleton
    fun provideDanDanPlayApi(
        baseClient: OkHttpClient,
        json: Json,
    ): DanDanPlayApi {
        val appId = BuildConfig.DANDANPLAY_APP_ID
        val appSecret = BuildConfig.DANDANPLAY_APP_SECRET
        val client = baseClient.newBuilder()
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", USER_AGENT)
                    .apply {
                        if (appId.isNotEmpty() && appSecret.isNotEmpty()) {
                            val timestamp = (System.currentTimeMillis() / 1_000L).toString()
                            header("X-AppId", appId)
                            header("X-Timestamp", timestamp)
                            header("X-Signature", sign(appId, timestamp, appSecret))
                        }
                    }
                    .build()
                chain.proceed(request)
            }
            .build()

        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(DanDanPlayApi::class.java)
    }

    /** 签名算法：`Base64(MD5(appId + timestamp + appSecret))`，标准 Base64 且不换行 */
    private fun sign(appId: String, timestamp: String, appSecret: String): String {
        val digest = MessageDigest.getInstance("MD5")
            .digest("$appId$timestamp$appSecret".toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }
}
