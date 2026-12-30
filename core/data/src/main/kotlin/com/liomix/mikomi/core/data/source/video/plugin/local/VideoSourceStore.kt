package com.liomix.mikomi.core.data.source.video.plugin.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.liomix.mikomi.core.data.source.video.api.ApiSource
import com.liomix.mikomi.core.data.source.video.plugin.rule.VideoRuleFormat
import com.liomix.mikomi.core.database.dao.VideoSourceDao
import com.liomix.mikomi.core.database.entity.VideoSourceEntity
import com.liomix.mikomi.core.model.video.VideoSource
import com.liomix.mikomi.core.model.video.VideoSourceKind
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 已安装源的本地存储：Room DAO 包装 + 首次从 assets/video 播种 + 内存快照。
 *
 * - 内置源顺序即优先级（[BUILTIN_ASSETS]），用户可改启停 / 排序；内置源被用户删掉后由
 *   已播种标记记住，不因再次启动复活；
 * - 升级时只覆盖「内置 + 用户未改（!edited）+ 版本更高」的行，保留启停与顺序；
 * - 出流与探测只读内存快照 [find]，不再每次查库；只有本类变更后刷新快照。
 */
@Singleton
class VideoSourceStore @Inject constructor(
    @ApplicationContext context: Context,
    private val dao: VideoSourceDao,
    private val apiSources: Set<@JvmSuppressWildcards ApiSource>,
) {

    private val appContext = context.applicationContext

    /** 记住已经播种过的内置源 id：删掉的内置源不复活，新增的内置源才会插入 */
    private val seededStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        produceFile = { File(appContext.filesDir, "datastore/$SEED_STORE_FILE") },
    )

    private val initMutex = Mutex()

    @Volatile
    private var snapshot: List<StoredSource>? = null

    /** 订阅全部已安装源（按 position 顺序）；首次订阅前先完成播种 */
    fun observeSources(): Flow<List<VideoSource>> = flow {
        ensureReady()
        emitAll(dao.observeAll().map { rows -> rows.map { it.toVideoSource() } })
    }

    /** 首次使用前确保播种完成并载入内存快照；之后的调用几乎零成本 */
    suspend fun ensureReady() {
        if (snapshot != null) return
        initMutex.withLock {
            if (snapshot != null) return
            seedBuiltIns()
            snapshot = loadSnapshot()
        }
    }

    /** 从内存快照取规则原文与摘要；不存在时返回 null（不查库） */
    suspend fun find(sourceId: String): StoredSource? {
        ensureReady()
        return snapshot?.firstOrNull { it.source.id == sourceId }
    }

    /** 快照列表（顺序即展示 / 优先级） */
    suspend fun allSources(): List<VideoSource> {
        ensureReady()
        return snapshot.orEmpty().map { it.source }
    }

    suspend fun setEnabled(sourceId: String, enabled: Boolean) {
        dao.setEnabled(sourceId, enabled)
        reloadSnapshot()
    }

    suspend fun delete(sourceId: String) {
        dao.deleteById(sourceId)
        reloadSnapshot()
    }

    suspend fun reorder(sourceIds: List<String>) {
        dao.reorder(sourceIds)
        reloadSnapshot()
    }

    private suspend fun reloadSnapshot() {
        snapshot = loadSnapshot()
    }

    private suspend fun loadSnapshot(): List<StoredSource> =
        dao.getAll().map { entity ->
            StoredSource(source = entity.toVideoSource(), json = entity.json)
        }

    /** 从 assets/video 播种内置源；顺序 → position，版本更高且未编辑则覆盖 */
    private suspend fun seedBuiltIns() {
        val seededIds = seededStore.data.first()[SEEDED_IDS_KEY].orEmpty()
        val updatedSeeded = seededIds.toMutableSet()
        val existing = dao.getAll().associateBy { it.id }
        var nextPosition = (existing.values.maxOfOrNull { it.position } ?: -1) + 1

        for (assetName in BUILTIN_ASSETS) {
            val json = readAsset(assetName) ?: continue
            val meta = try {
                VideoRuleFormat.metaOf(json)
            } catch (e: Exception) {
                continue
            }
            val sourceId = assetName.removeSuffix(".json")
            val existingRow = existing[sourceId]

            if (existingRow == null) {
                if (sourceId in seededIds) continue // 用户删过的内置源，不复活
                dao.upsert(
                    VideoSourceEntity(
                        id = sourceId,
                        kind = VideoSourceKind.Plugin.toStorageName(),
                        name = meta.name,
                        engineId = meta.engineId,
                        version = meta.version,
                        baseUrl = meta.baseUrl,
                        json = json,
                        enabled = true,
                        position = nextPosition++,
                        builtIn = true,
                        edited = false,
                    ),
                )
                updatedSeeded += sourceId
            } else {
                if (existingRow.builtIn) updatedSeeded += sourceId
                if (existingRow.builtIn && !existingRow.edited && meta.version > existingRow.version) {
                    dao.upsert(
                        existingRow.copy(
                            name = meta.name,
                            engineId = meta.engineId,
                            version = meta.version,
                            baseUrl = meta.baseUrl,
                            json = json,
                        ),
                    )
                }
            }
        }

        for (api in apiSources.sortedBy { it.sourceId }) {
            val sourceId = api.sourceId
            val existingRow = existing[sourceId]
            if (existingRow == null) {
                if (sourceId in seededIds) continue // 用户删过的内置源，不复活
                dao.upsert(
                    VideoSourceEntity(
                        id = sourceId,
                        kind = VideoSourceKind.Api.toStorageName(),
                        name = api.name,
                        engineId = "",
                        version = API_SOURCE_VERSION,
                        baseUrl = api.baseUrl,
                        json = "",
                        enabled = true,
                        position = nextPosition++,
                        builtIn = true,
                        edited = false,
                    ),
                )
                updatedSeeded += sourceId
            } else {
                if (existingRow.builtIn) updatedSeeded += sourceId
                val isApi = existingRow.kind == VideoSourceKind.Api.toStorageName()
                if (existingRow.builtIn && isApi &&
                    (existingRow.name != api.name || existingRow.baseUrl != api.baseUrl)
                ) {
                    dao.upsert(existingRow.copy(name = api.name, baseUrl = api.baseUrl))
                }
            }
        }

        if (updatedSeeded != seededIds) {
            seededStore.edit { preferences -> preferences[SEEDED_IDS_KEY] = updatedSeeded }
        }
    }

    private fun readAsset(assetName: String): String? = try {
        appContext.assets.open("video/$assetName")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
    } catch (e: IOException) {
        null
    }

    private companion object {
        /** 内置资产顺序即默认优先级（DM84 主力在第一）；API 源排在插件源之后 */
        val BUILTIN_ASSETS = listOf(
            "DM84.json",
            "7sefun.json",
            "LMM21.json",
            "KEKE.json",
            "K9DM.json",
            "LIBVIO.json",
            "CYFZ.json",
            "SKR.json",
            "XMFYY.json",
        )
        const val API_SOURCE_VERSION = 1
        const val SEED_STORE_FILE = "video_seed.preferences_pb"
        val SEEDED_IDS_KEY = stringSetPreferencesKey("seeded_ids")
    }
}
