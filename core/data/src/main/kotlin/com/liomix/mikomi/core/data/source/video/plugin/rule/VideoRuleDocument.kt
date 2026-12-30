package com.liomix.mikomi.core.data.source.video.plugin.rule

import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.model.video.VideoSourceException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject

/**
 * 一份插件规则在运行时真正用得到的字段：地址模板、XPath、UA 与出流引擎标识。
 *
 * 只描述「这份源说了什么」：规则里的 `useWebview` / `useNativePlayer` 等提示字段不解析，
 * 出流怎么走由 engineId 对应的 resolver 决定，不让源作者的一个提示字段锁死整条线路。
 * 解析失败一律算规则坏了（RuleBroken），detail 就是出问题的字段名。
 *
 * 同构镜像站：`baseURL` 可用 `|` 分隔多个镜像（`https://a.com|https://b.com`），第一个是主域名；
 * 搜索会按顺序在每个镜像上尝试，`searchURL` 里写 `@base` 表示镜像根（也可写相对地址或绝对地址）。
 */
class VideoRuleDocument private constructor(
    val name: String,
    val baseUrls: List<String>,
    val userAgent: String,
    /** 规则声明的出流引擎标识；缺失时为空串，由 registry 落回通用网页嗅探 */
    val engineId: String,
    /** 搜索地址模板，含 `@keyword` 占位，可含 `@base` 占位 */
    val searchUrl: String,
    val searchList: String,
    val searchName: String,
    val searchResult: String,
    /** 分线路容器的 XPath；为空时按单线路处理 */
    val chapterRoads: String,
    val chapterResult: String,
) {

    /** 主域名（第一个镜像）；单域名规则就是它本身 */
    val baseUrl: String
        get() = baseUrls.firstOrNull().orEmpty()

    /**
     * 按镜像顺序生成搜索地址（关键词已编码好）：
     * - 模板含 `@base` → 换成镜像根；
     * - 模板是相对地址（`/` 开头）→ 拼在镜像后；
     * - 模板是绝对地址且与镜像不同源 → 只换 scheme/host/port，保留路径与查询参数；
     * - baseURL 为空时原样返回模板一条。
     */
    fun searchUrls(encodedKeyword: String): List<String> {
        val template = searchUrl.replace(KEYWORD_TOKEN, encodedKeyword)
        if (baseUrls.isEmpty()) return listOf(template)
        return baseUrls.map { base -> anchoredSearchUrl(base, template) }
    }

    private fun anchoredSearchUrl(base: String, template: String): String {
        val normalizedBase = base.trimEnd('/')
        if (BASE_TOKEN in template) return template.replace(BASE_TOKEN, normalizedBase)
        if (template.startsWith("/")) return normalizedBase + template
        val baseHttp = normalizedBase.toHttpUrlOrNull() ?: return template
        val templateHttp = template.toHttpUrlOrNull() ?: return template
        val sameOrigin = templateHttp.scheme == baseHttp.scheme &&
            templateHttp.host == baseHttp.host &&
            templateHttp.port == baseHttp.port
        if (sameOrigin) return template
        return templateHttp.newBuilder()
            .scheme(baseHttp.scheme)
            .host(baseHttp.host)
            .port(baseHttp.port)
            .build()
            .toString()
    }

    companion object {

        const val BASE_URL_SEPARATOR = "|"
        const val BASE_TOKEN = "@base"
        private const val KEYWORD_TOKEN = "@keyword"

        fun parse(json: String): VideoRuleDocument {
            val root = try {
                JSONObject(json)
            } catch (e: Exception) {
                throw VideoSourceException(VideoFailureReason.RuleBroken, "JSON", e)
            }
            return VideoRuleDocument(
                name = root.optString("name").trim(),
                baseUrls = parseBaseUrls(root.optString("baseURL")),
                userAgent = root.optString("userAgent").trim(),
                engineId = root.optString("engine").trim(),
                // 搜索字段允许留空：搜索走站点 JSON 接口的源（SearchApi）用不到 XPath，
                // 普通源的缺字段由引擎在搜索前按 RuleBroken 报出来
                searchUrl = root.optString("searchURL").trim(),
                searchList = root.optString("searchList").trim(),
                searchName = root.optString("searchName").trim(),
                searchResult = root.optString("searchResult").trim(),
                chapterRoads = root.optString("chapterRoads").trim(),
                chapterResult = root.required("chapterResult"),
            )
        }

        /** 拆出 `baseURL` 里的镜像列表；空白项丢弃，没有时为空列表 */
        fun parseBaseUrls(raw: String): List<String> =
            raw.split(BASE_URL_SEPARATOR).map(String::trim).filter(String::isNotEmpty)

        /** 关键字段缺失或空白都算坏规则，没有默认值可用 */
        private fun JSONObject.required(key: String): String =
            optString(key).trim().takeIf { it.isNotEmpty() }
                ?: throw VideoSourceException(VideoFailureReason.RuleBroken, key)
    }
}
