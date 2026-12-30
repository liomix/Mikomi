package com.liomix.mikomi.core.data.source.video.plugin.engine

import com.liomix.mikomi.core.data.source.video.plugin.rule.VideoRuleDocument
import com.liomix.mikomi.core.data.source.video.plugin.rule.VideoRuleSelector
import com.liomix.mikomi.core.data.source.video.plugin.rule.attr
import com.liomix.mikomi.core.data.source.video.plugin.rule.text
import com.liomix.mikomi.core.data.source.video.plugin.stream.SearchApi
import com.liomix.mikomi.core.data.source.video.plugin.stream.SearchDecorator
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

    /**
     * 按规则搜索：命中按页面出现顺序返回；空列表表示源能跑但没搜到。
     *
     * 规则可声明多个同构镜像（baseURL 用 `|` 分隔）：按顺序尝试，抓页失败换下一个镜像，
     * 第一个成功抓到的页面就按它的结果返回（不因搜不到而重复打其他镜像）。
     */
    suspend fun search(rule: VideoRuleDocument, keyword: String): List<VideoSearchHit> {
        (resolverFor(rule.engineId) as? SearchApi)?.let { return it.search(rule, keyword) }
        requireSearchRule(rule)
        val encodedKeyword = URLEncoder.encode(keyword, Charsets.UTF_8.name())
        var lastFailure: Exception? = null
        for (url in rule.searchUrls(encodedKeyword)) {
            try {
                return searchAt(rule, url)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastFailure = e
            }
        }
        val cause = lastFailure
        if (cause is VideoSourceException) throw cause
        throw VideoSourceException(
            VideoFailureReason.NetworkError,
            cause?.message ?: rule.name,
            cause,
        )
    }

    /** 非 [SearchApi] 源必须把搜索规则写全；缺字段按坏规则报，detail 为字段名 */
    private fun requireSearchRule(rule: VideoRuleDocument) {
        if (rule.searchUrl.isBlank()) throw VideoSourceException(VideoFailureReason.RuleBroken, "searchURL")
        if (rule.searchList.isBlank()) throw VideoSourceException(VideoFailureReason.RuleBroken, "searchList")
        if (rule.searchName.isBlank()) throw VideoSourceException(VideoFailureReason.RuleBroken, "searchName")
        if (rule.searchResult.isBlank()) throw VideoSourceException(VideoFailureReason.RuleBroken, "searchResult")
    }

    private suspend fun searchAt(rule: VideoRuleDocument, url: String): List<VideoSearchHit> {
        val fetchUrl = decorateSearch(rule, url)
        val referer = rule.baseUrl.ifBlank { null }
        var html = fetchPage(rule, fetchUrl, referer)
        val gate = gateFor(rule)
        if (gate != null && gate.isChallenge(html) && unlock(gate, rule, url)) {
            html = fetchPage(rule, fetchUrl, referer)
        }
        val document = VideoRuleSelector.document(html, fetchUrl)
        return VideoRuleSelector.select(document, rule.searchList).mapNotNull { node ->
            val title = VideoRuleSelector.firstText(node, rule.searchName) ?: return@mapNotNull null
            val href = VideoRuleSelector.firstHref(node, rule.searchResult, fetchUrl) ?: return@mapNotNull null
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

    /** 站点 resolver 在搜索前补参数（如 keke 首页令牌）；未声明则用原地址 */
    private suspend fun decorateSearch(rule: VideoRuleDocument, url: String): String {
        val decorator = resolverFor(rule.engineId) as? SearchDecorator ?: return url
        return decorator.decorate(rule, url)
    }

    /** 搜索页撞上站点验证挑战时，让声明了 [SearchGate] 的站点 resolver 解锁一次 */
    private fun gateFor(rule: VideoRuleDocument): SearchGate? =
        resolverFor(rule.engineId) as? SearchGate

    private suspend fun unlock(gate: SearchGate, rule: VideoRuleDocument, url: String): Boolean = try {
        gate.unlock(rule, url)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    /** 按 engineId 取站点 resolver；不认识的 engine 视为没有钩子，交给通用流程 */
    private fun resolverFor(engineId: String): Any? = try {
        resolvers.resolverFor(engineId)
    } catch (e: VideoSourceException) {
        null
    }

    /** 量首集页延迟：超时 / 网络失败都算量不到（null），绝不让它把探源拖成失败 */
    private suspend fun measureLatency(url: String, headers: Map<String, String>): Long? = try {
        pageClient.measureLatency(url, headers)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** 抓页并把传输异常统一翻译成 VideoSourceException；403 时让站点验证门解锁一次再重试 */
    private suspend fun fetchPage(rule: VideoRuleDocument, url: String, referer: String?): String {
        val request = PageRequest(url, PlaybackHeaders.page(rule.userAgent, referer))
        try {
            return pageClient.fetchPage(request)
        } catch (e: HttpStatusException) {
            if (e.statusCode == HTTP_FORBIDDEN) {
                val gate = gateFor(rule)
                if (gate != null && unlock(gate, rule, url)) {
                    return fetchPageOnce(request, url)
                }
            }
            throw VideoSourceException(VideoFailureReason.HttpError, "HTTP ${e.statusCode}", e)
        } catch (e: IOException) {
            throw VideoSourceException(VideoFailureReason.NetworkError, e.message ?: e::class.java.simpleName, e)
        } catch (e: IllegalArgumentException) {
            throw VideoSourceException(VideoFailureReason.RuleBroken, url, e)
        }
    }

    private suspend fun fetchPageOnce(request: PageRequest, url: String): String = try {
        pageClient.fetchPage(request)
    } catch (e: HttpStatusException) {
        throw VideoSourceException(VideoFailureReason.HttpError, "HTTP ${e.statusCode}", e)
    } catch (e: IOException) {
        throw VideoSourceException(VideoFailureReason.NetworkError, e.message ?: e::class.java.simpleName, e)
    } catch (e: IllegalArgumentException) {
        throw VideoSourceException(VideoFailureReason.RuleBroken, url, e)
    }

    private companion object {
        const val HTTP_FORBIDDEN = 403
    }
}
