package com.liomix.mikomi.core.data.source.video.plugin.engine

import com.liomix.mikomi.core.data.source.video.plugin.rule.VideoRuleDocument
import com.liomix.mikomi.core.data.source.video.plugin.rule.VideoRuleSelector
import com.liomix.mikomi.core.data.source.video.plugin.rule.attr
import com.liomix.mikomi.core.data.source.video.plugin.rule.text
import com.liomix.mikomi.core.data.source.video.plugin.stream.SearchGate
import com.liomix.mikomi.core.data.source.video.plugin.stream.StreamResolverRegistry
import com.liomix.mikomi.core.data.source.video.shared.PlaybackHeaders
import com.liomix.mikomi.core.model.video.VideoEpisode
import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.model.video.VideoLine
import com.liomix.mikomi.core.model.video.VideoSearchHit
import com.liomix.mikomi.core.model.video.VideoSourceException
import com.liomix.mikomi.core.network.video.plugin.HttpStatusException
import com.liomix.mikomi.core.network.video.plugin.PageClient
import com.liomix.mikomi.core.network.video.plugin.PageRequest
import java.io.IOException
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.w3c.dom.Node

/**
 * 插件源的「搜索 → 剧集」引擎：只按规则抓页面、跑 XPath，不判断出流怎么走。
 *
 * 搜索与剧集各自独立抓页、互不缓存（两者模板可以完全不同，缓存中间结果只会掩盖问题）。
 */
@Singleton
class VideoSourceEngine @Inject constructor(
    private val pageClient: PageClient,
    private val resolvers: StreamResolverRegistry,
) {

    /** 按规则搜索：命中按页面出现顺序返回；空列表表示源能跑但没搜到 */
    suspend fun search(rule: VideoRuleDocument, keyword: String): List<VideoSearchHit> {
        val url = rule.searchUrl.replace(KEYWORD_TOKEN, URLEncoder.encode(keyword, Charsets.UTF_8.name()))
        val html = unlockIfChallenged(rule, url, fetchPage(rule, url, rule.baseUrl.ifBlank { null }))
        val document = VideoRuleSelector.document(html, url)
        return VideoRuleSelector.select(document, rule.searchList).mapNotNull { node ->
            val title = VideoRuleSelector.firstText(node, rule.searchName) ?: return@mapNotNull null
            val href = VideoRuleSelector.firstHref(node, rule.searchResult, url) ?: return@mapNotNull null
            VideoSearchHit(title = title, url = href)
        }
    }

    /**
     * 取一部片的线路与剧集。
     *
     * `chapterRoads` 为空时按单线路处理：整页当一条线路，直接按 `chapterResult` 取链接。
     * 线路名由我们按顺序编号（不读站点文本，那是所有集名拼在一起）；先过滤空线路再编号。
     */
    suspend fun episodes(rule: VideoRuleDocument, detailUrl: String): List<VideoLine> {
        val html = fetchPage(rule, detailUrl, rule.baseUrl.ifBlank { null })
        val document = VideoRuleSelector.document(html, detailUrl)
        val roads: List<Node> = if (rule.chapterRoads.isBlank()) {
            listOf(document)
        } else {
            VideoRuleSelector.select(document, rule.chapterRoads)
        }
        val rawLines = roads
            .map { road ->
                VideoRuleSelector.select(road, VideoRuleSelector.scoped(rule.chapterResult))
                    .mapIndexedNotNull { position, link ->
                        val rawHref = link.attr("href") ?: link.attr("data-href")
                        val href = VideoRuleSelector.resolve(detailUrl, rawHref) ?: return@mapIndexedNotNull null
                        VideoEpisode(
                            title = link.text().orEmpty().ifBlank { "第 ${position + 1} 集" },
                            url = href,
                        )
                    }
            }
            .filter { it.isNotEmpty() }
        val headers = PlaybackHeaders.page(rule.userAgent, rule.baseUrl.ifBlank { null })
        return coroutineScope {
            rawLines.mapIndexed { index, episodes ->
                async {
                    val latencyMs = measureLatency(episodes.first().url, headers)
                    VideoLine(name = "线路${index + 1}", episodes = episodes, latencyMs = latencyMs)
                }
            }.awaitAll()
        }
    }

    /** 搜索页撞上站点验证挑战时，让声明了 [SearchGate] 的站点 resolver 解锁一次再重抓；其余情况原样返回 */
    private suspend fun unlockIfChallenged(rule: VideoRuleDocument, url: String, html: String): String {
        val gate = try {
            resolvers.resolverFor(rule.engineId) as? SearchGate
        } catch (e: VideoSourceException) {
            null
        } ?: return html
        if (!gate.isChallenge(html)) return html
        val unlocked = try {
            gate.unlock(rule, url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
        if (!unlocked) return html
        return fetchPage(rule, url, rule.baseUrl.ifBlank { null })
    }

    /** 量首集页延迟：超时 / 网络失败都算量不到（null），绝不让它把探源拖成失败 */
    private suspend fun measureLatency(url: String, headers: Map<String, String>): Long? = try {
        pageClient.measureLatency(url, headers)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** 抓页并把传输异常统一翻译成 VideoSourceException */
    private suspend fun fetchPage(rule: VideoRuleDocument, url: String, referer: String?): String {
        val headers = PlaybackHeaders.page(rule.userAgent, referer)
        return try {
            pageClient.fetchPage(PageRequest(url, headers))
        } catch (e: HttpStatusException) {
            throw VideoSourceException(VideoFailureReason.HttpError, "HTTP ${e.statusCode}", e)
        } catch (e: IOException) {
            throw VideoSourceException(VideoFailureReason.NetworkError, e.message ?: e::class.java.simpleName, e)
        } catch (e: IllegalArgumentException) {
            throw VideoSourceException(VideoFailureReason.RuleBroken, url, e)
        }
    }

    private companion object {
        const val KEYWORD_TOKEN = "@keyword"
    }
}
