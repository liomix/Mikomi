package com.liomix.mikomi.core.data.repository.impl

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.liomix.mikomi.core.data.repository.SearchHistoryRepository
import com.liomix.mikomi.core.datastore.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * 搜索历史的 DataStore 实现：独立文件持久化，进程重启 / 退出页面后仍在。
 *
 * - 单独一个 DataStore 文件：写历史不该让用户设置流（共享的 preferences）跟着重发；
 * - 顺序有意义（新 → 旧），所以存成一个按换行分隔的字符串，而不是无序的 stringSet；
 *   关键词来自单行输入框，本身不含换行；
 * - 在 [ApplicationScope] 里 Eagerly 收集成热流，页面第一帧就能用 `.value` 拿到当前历史。
 */
@Singleton
class SearchHistoryRepositoryImpl @Inject constructor(
    @ApplicationContext context: Context,
    @ApplicationScope scope: CoroutineScope,
) : SearchHistoryRepository {

    private val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        produceFile = { File(context.applicationContext.filesDir, "datastore/$STORE_FILE") },
    )

    override val history: StateFlow<List<String>> = dataStore.data
        .catch { throwable ->
            // 读失败按空历史处理：历史丢了不该把搜索页打成错误态
            if (throwable is IOException) emit(emptyPreferences()) else throw throwable
        }
        .map { preferences -> parse(preferences[HistoryKey]) }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList(),
        )

    override suspend fun record(keyword: String) {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return
        dataStore.edit { preferences ->
            val current = parse(preferences[HistoryKey])
            val updated = listOf(trimmed) + current.filterNot { it == trimmed }
            preferences[HistoryKey] = updated.joinToString(Separator)
        }
    }

    override suspend fun remove(keyword: String) {
        dataStore.edit { preferences ->
            val current = parse(preferences[HistoryKey])
            val updated = current.filterNot { it == keyword }
            if (updated.isEmpty()) {
                preferences.remove(HistoryKey)
            } else {
                preferences[HistoryKey] = updated.joinToString(Separator)
            }
        }
    }

    override suspend fun clear() {
        dataStore.edit { it.remove(HistoryKey) }
    }

    private fun parse(raw: String?): List<String> =
        raw?.split(Separator)?.filter { it.isNotBlank() }.orEmpty()

    private companion object {
        const val STORE_FILE = "search_history.preferences_pb"
        const val Separator = "\n"
        val HistoryKey = stringPreferencesKey("history")
    }
}
