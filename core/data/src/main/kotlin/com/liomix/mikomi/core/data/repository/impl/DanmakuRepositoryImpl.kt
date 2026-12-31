package com.liomix.mikomi.core.data.repository.impl

import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.common.map
import com.liomix.mikomi.core.danmaku.timeline.DanmakuTimeline
import com.liomix.mikomi.core.data.repository.DanmakuFeed
import com.liomix.mikomi.core.data.repository.DanmakuRepository
import com.liomix.mikomi.core.data.repository.DanmakuStatus
import com.liomix.mikomi.core.data.source.danmaku.DanmakuQuery
import com.liomix.mikomi.core.data.source.danmaku.DanmakuSourceRegistry
import com.liomix.mikomi.core.database.dao.DanmakuDao
import com.liomix.mikomi.core.database.entity.DanmakuCacheEntity
import com.liomix.mikomi.core.model.Danmaku
import com.liomix.mikomi.core.model.DanmakuMode
import com.liomix.mikomi.core.model.DefaultDanmakuColor
import com.liomix.mikomi.core.model.DefaultDanmakuFontSize
import java.net.URLDecoder
import java.net.URLEncoder
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * 弹幕仓库实现：Room 缓存优先 + 过期刷新 + 失败降级。
 *
 * - 缓存按 `animeId + episode` 存一行，正文是源无关的弹幕文本行（编解码见文件末尾）；
 * - 超过 [CACHE_TTL_MS] 视为过期：先发旧缓存给页面，再联网刷新，成功覆盖缓存、失败保留旧缓存；
 * - 只有「无缓存 + 刷新失败」才发 `Failed`，有旧缓存时刷新失败静默降级为旧内容；
 * - 刷新 = 注册表匹配源条目 → 对应源取弹幕 → 建时间轴并写缓存；未匹配到源不写缓存。
 */
class DanmakuRepositoryImpl @Inject constructor(
    private val danmakuDao: DanmakuDao,
    private val sourceRegistry: DanmakuSourceRegistry,
) : DanmakuRepository {

    override fun observe(animeId: String, title: String, episode: Int): Flow<DanmakuFeed> = flow {
        val episodeKey = episode.toString()
        val cached = danmakuDao.find(animeId, episodeKey)
        val cachedTimeline = cached?.let { decodeCachedDanmaku(it.content) }
        if (cachedTimeline != null) {
            emit(DanmakuFeed(timeline = cachedTimeline, status = DanmakuStatus.Ready))
        } else {
            emit(DanmakuFeed(status = DanmakuStatus.Loading))
        }
        if (cached != null && isFresh(cached.fetchedAtEpochMs)) return@flow

        when (val result = refresh(animeId, episodeKey, DanmakuQuery(title, episode))) {
            is DataResult.Success -> {
                val refreshed = result.value
                when {
                    refreshed != null -> emit(DanmakuFeed(timeline = refreshed, status = DanmakuStatus.Ready))
                    // 未匹配到任何源：不是失败，只是这一集没有弹幕
                    cachedTimeline == null -> emit(DanmakuFeed(timeline = DanmakuTimeline.Empty, status = DanmakuStatus.Ready))
                }
            }
            is DataResult.Failure -> if (cachedTimeline == null) {
                emit(DanmakuFeed(status = DanmakuStatus.Failed))
            }
        }
    }

    /** 联网刷新并回写缓存；`Success(null)` 表示所有源都未匹配到这一集 */
    private suspend fun refresh(
        animeId: String,
        episodeKey: String,
        query: DanmakuQuery,
    ): DataResult<DanmakuTimeline?> {
        val match = when (val result = sourceRegistry.match(query)) {
            is DataResult.Failure -> return result
            is DataResult.Success -> result.value ?: return DataResult.Success(null)
        }
        return sourceRegistry.fetch(match).map { items ->
            val timeline = DanmakuTimeline.of(items)
            danmakuDao.upsert(
                DanmakuCacheEntity(
                    animeId = animeId,
                    episodeId = episodeKey,
                    source = match.sourceId,
                    content = encodeDanmaku(items),
                    fetchedAtEpochMs = System.currentTimeMillis(),
                ),
            )
            timeline
        }
    }

    private fun isFresh(fetchedAtEpochMs: Long): Boolean =
        System.currentTimeMillis() - fetchedAtEpochMs < CACHE_TTL_MS

    private companion object {
        /** 弹幕会随新观众补发缓慢增长：一天内重复进入直接用缓存，超过一天重新拉取 */
        const val CACHE_TTL_MS = 24 * 60 * 60 * 1000L
    }
}

/**
 * 缓存正文编解码：一行一条弹幕，逗号分隔六段 —— `id,timeMs,modeName,color,fontSize,编码文本`。
 *
 * 文本做 URL 编码，弹幕里的逗号 / 换行 / 百分号都不会破坏行结构；
 * 模式存枚举名而非序号，后续枚举增删不影响已缓存的旧行。
 */
private fun encodeDanmaku(items: List<Danmaku>): String = items.joinToString("\n") { item ->
    listOf(
        item.id.toString(),
        item.timeMs.toString(),
        item.mode.name,
        item.color.toString(),
        item.fontSize.toString(),
        URLEncoder.encode(item.text, Charsets.UTF_8.name()),
    ).joinToString(",")
}

private fun decodeCachedDanmaku(content: String): DanmakuTimeline {
    if (content.isBlank()) return DanmakuTimeline.Empty
    val items = content.lineSequence().mapNotNull(::decodeDanmakuLine).toList()
    return DanmakuTimeline.of(items)
}

private fun decodeDanmakuLine(line: String): Danmaku? {
    val parts = line.split(',', limit = 6)
    if (parts.size != 6) return null
    val id = parts[0].toLongOrNull() ?: return null
    val timeMs = parts[1].toLongOrNull() ?: return null
    val mode = DanmakuMode.entries.firstOrNull { it.name == parts[2] } ?: return null
    val color = parts[3].toIntOrNull() ?: DefaultDanmakuColor
    val fontSize = parts[4].toIntOrNull() ?: DefaultDanmakuFontSize
    val text = runCatching { URLDecoder.decode(parts[5], Charsets.UTF_8.name()) }.getOrNull() ?: return null
    return Danmaku(
        id = id,
        timeMs = timeMs,
        mode = mode,
        text = text,
        color = color,
        fontSize = fontSize,
    )
}
