package com.liomix.mikomi.core.data.source.video.plugin.rule

import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.model.video.VideoSourceException
import org.json.JSONObject

/**
 * 一份插件规则在运行时真正用得到的字段：地址模板、XPath、UA 与出流引擎标识。
 *
 * 只描述「这份源说了什么」：规则里的 `useWebview` / `useNativePlayer` 等提示字段不解析，
 * 出流怎么走由 engineId 对应的 resolver 决定，不让源作者的一个提示字段锁死整条线路。
 * 解析失败一律算规则坏了（RuleBroken），detail 就是出问题的字段名。
 */
class VideoRuleDocument private constructor(
    val name: String,
    val baseUrl: String,
    val userAgent: String,
    /** 规则声明的出流引擎标识；缺失时为空串，由 registry 落回通用网页嗅探 */
    val engineId: String,
    /** 搜索地址模板，含 `@keyword` 占位 */
    val searchUrl: String,
    val searchList: String,
    val searchName: String,
    val searchResult: String,
    /** 分线路容器的 XPath；为空时按单线路处理 */
    val chapterRoads: String,
    val chapterResult: String,
) {

    companion object {

        fun parse(json: String): VideoRuleDocument {
            val root = try {
                JSONObject(json)
            } catch (e: Exception) {
                throw VideoSourceException(VideoFailureReason.RuleBroken, "JSON", e)
            }
            return VideoRuleDocument(
                name = root.optString("name").trim(),
                baseUrl = root.optString("baseURL").trim(),
                userAgent = root.optString("userAgent").trim(),
                engineId = root.optString("engine").trim(),
                searchUrl = root.required("searchURL"),
                searchList = root.required("searchList"),
                searchName = root.required("searchName"),
                searchResult = root.required("searchResult"),
                chapterRoads = root.optString("chapterRoads").trim(),
                chapterResult = root.required("chapterResult"),
            )
        }

        /** 关键字段缺失或空白都算坏规则，没有默认值可用 */
        private fun JSONObject.required(key: String): String =
            optString(key).trim().takeIf { it.isNotEmpty() }
                ?: throw VideoSourceException(VideoFailureReason.RuleBroken, key)
    }
}
