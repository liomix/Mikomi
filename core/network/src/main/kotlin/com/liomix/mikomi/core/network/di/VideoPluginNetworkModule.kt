package com.liomix.mikomi.core.network.di

import com.liomix.mikomi.core.network.video.plugin.PageClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import okhttp3.OkHttpClient

/**
 * 视频插件源的网络装配：用共享底座 [OkHttpClient] 派生页面专用的 [PageClient]。
 *
 * 页面客户端自带会话 Cookie 与短超时，实例必须单例——Cookie 会话正是跨请求存在的。
 */
@Module
@InstallIn(SingletonComponent::class)
object VideoPluginNetworkModule {

    @Provides
    @Singleton
    fun providePageClient(baseClient: OkHttpClient): PageClient = PageClient(baseClient)
}
