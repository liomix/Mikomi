package com.liomix.mikomi.core.data.cache

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first

/**
 * 所有缓存分区的刷新时间统一收口在这里，不混进条目行或业务表。
 *
 * 刷新时间是「这份缓存什么时候成功更新过」的元数据，不是任何一条数据的属性：
 * - 条目表只存内容；轮播/动漫区的分页游标归各自实体；
 * - 缓存写入成功后调用 [markRefreshed] 记一次；判断是否过期读 [refreshedAt]；
 * - 持久化在独立的 DataStore 文件（见 [CacheModule]），进程被杀/重进页面仍有效。
 */
@Singleton
class CacheTimestamps @Inject constructor(
    @CacheRefreshDataStore private val dataStore: DataStore<Preferences>,
) {

    /**
     * 某分区最近一次成功刷新的时间；从未刷新过返回 null（视为过期）。
     *
     * DataStore 读失败按「没有记录」处理：宁可刷新一次，也不要因为本地元数据读不出而卡住。
     */
    suspend fun refreshedAt(key: CacheArea): Long? =
        dataStore.data
            .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
            .first()[key.timestampPreferenceKey]
            ?.takeIf { it > 0L }

    /** 记录某分区刷新成功的时间，默认取当前时间 */
    suspend fun markRefreshed(
        key: CacheArea,
        atEpochMs: Long = System.currentTimeMillis(),
    ) {
        dataStore.edit { preferences -> preferences[key.timestampPreferenceKey] = atEpochMs }
    }
}

private val CacheArea.timestampPreferenceKey
    get() = longPreferencesKey("refreshed_at_${storageKey}")
