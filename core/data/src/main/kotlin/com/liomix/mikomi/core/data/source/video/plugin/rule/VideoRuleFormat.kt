package com.liomix.mikomi.core.data.source.video.plugin.rule

import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.model.video.VideoSourceException
import org.json.JSONObject

/** 规则 JSON 里用于落库 / 展示的元信息（不解析 XPath 等正文） */
data class VideoRuleMeta(
    val name: String,
    val baseUrl: String,
    val engineId: String,
    val version: Int,
)

/**
 * 插件规则 JSON 的统一读写口径：播种、安装、编辑校验与美化共用这一份，不允许两套校验。
 */
object VideoRuleFormat {

    /**
     * 解析元信息并校验关键字段（name / baseURL）；失败抛 RuleBroken，detail 为字段名。
     */
    fun metaOf(json: String): VideoRuleMeta {
        val root = try {
            JSONObject(json)
        } catch (e: Exception) {
            throw VideoSourceException(VideoFailureReason.RuleBroken, "JSON", e)
        }
        val name = root.optString("name").trim()
        if (name.isEmpty()) throw VideoSourceException(VideoFailureReason.RuleBroken, "name")
        val baseUrls = VideoRuleDocument.parseBaseUrls(root.optString("baseURL"))
        if (baseUrls.isEmpty()) throw VideoSourceException(VideoFailureReason.RuleBroken, "baseURL")
        if (baseUrls.any { !it.startsWith("http://") && !it.startsWith("https://") }) {
            throw VideoSourceException(VideoFailureReason.RuleBroken, "baseURL")
        }
        return VideoRuleMeta(
            name = name,
            baseUrl = baseUrls.first(),
            engineId = root.optString("engine").trim(),
            version = parseVersion(root.optString("version")),
        )
    }

    /** 重新缩进成 4 格；JSON 不合法时返回 null */
    fun pretty(json: String): String? = try {
        JSONObject(json).toString(4)
    } catch (e: Exception) {
        null
    }

    /** 版本取首个数字段（兼容 "1.4" / "2" 这类写法），缺省为 1 */
    private fun parseVersion(raw: String): Int =
        VERSION_DIGITS.find(raw)?.value?.toIntOrNull()?.takeIf { it > 0 } ?: 1

    private val VERSION_DIGITS = Regex("\\d+")
}
