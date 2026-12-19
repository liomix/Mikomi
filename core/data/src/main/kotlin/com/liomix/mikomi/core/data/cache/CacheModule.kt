package com.liomix.mikomi.core.data.cache

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Qualifier
import javax.inject.Singleton

/**
 * 缓存刷新时间的存储文件：`datastore/cache_refresh.preferences_pb`。
 *
 * 和用户设置分开一个 DataStore 文件：缓存刷新是内部元数据，写它不该让用户设置的
 * 订阅跟着失效，用户改设置也不挤占缓存时间的读写。
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class CacheRefreshDataStore

@Module
@InstallIn(SingletonComponent::class)
object CacheModule {

    private const val DATA_STORE_FILE = "cache_refresh.preferences_pb"

    @Provides
    @Singleton
    @CacheRefreshDataStore
    fun provideCacheRefreshDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        produceFile = { File(context.applicationContext.filesDir, "datastore/$DATA_STORE_FILE") },
    )
}
