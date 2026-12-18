package com.liomix.mikomi.feature.map.web

import android.content.Context
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** 搜索回传的条数上限：与 `search.js` 里的 `limit` 一致 */
internal const val SEARCH_HIT_LIMIT = 40

/** 未输入时的「最近更新」条数：一屏能扫完，再多就成了一屏没有搜索的列表 */
internal const val LATEST_HIT_LIMIT = 10

/**
 * 注入地图页面的脚本。
 *
 * 脚本是 `src/main/assets/scripts/` 下的独立 .js 文件，这里只负责「读一次、替换占位符」。
 * 三条约定：
 *
 * - 每段脚本都是自包含 IIFE，重复求值没有副作用 —— 首屏脚本比注入更晚执行也不会空窗；
 * - 带参数的脚本用占位符 + 替换，不用 Kotlin 模板（JS 里 `$` 太常见）；
 * - 字符串参数一律经 JSON 序列化成 JS 字面量，引号 / 反斜杠 / 换行都由序列化兜住。
 *
 * 放在 assets 而不是塞进 Kotlin 字符串：这几个脚本加起来一千多行，写在字符串里既没有
 * 语法高亮，也没法单独打开读或改。读一次缓存在内存里，不进 APK 的 dex 也就不会拖慢启动。
 *
 * 缓存只存文件内容，不持有 `Context`。全部方法都要求在主线程调用
 * （`evaluateJavascript` 的硬约束）。
 */
internal object MapScripts {

    private const val DIR = "scripts"

    private val cache = mutableMapOf<String, String>()

    private fun read(context: Context, name: String): String =
        cache.getOrPut(name) {
            context.assets.open("$DIR/$name").bufferedReader().use { it.readText() }
        }

    /**
     * 藏掉站点自己的浮层/控件，并接住它那块启动页。
     *
     * @param bangumisListTop 站点那排作品筛选圆头像的 CSS `top`（形如 `84.0px`）；
     *   null 表示页面还没量到搜索框底边，那排先不显示
     */
    fun hideOverlay(context: Context, bangumisListTop: String? = null): String =
        read(context, "hide_overlay.js")
            .replace("__BANGUMIS_LIST_TOP__", literal(bangumisListTop ?: ""))

    /** 地图画出来没有：0 没画、1 瓦片齐了、2 可以看 */
    fun mapReady(context: Context): String = read(context, "map_ready.js")

    fun search(context: Context, keyword: String, limit: Int = SEARCH_HIT_LIMIT): String =
        read(context, "search.js")
            .replace("__KEYWORD__", literal(keyword))
            .replace("__LIMIT__", limit.toString())

    fun latest(context: Context, limit: Int = LATEST_HIT_LIMIT): String =
        read(context, "latest.js").replace("__LIMIT__", limit.toString())

    /** 把站点里「返回地图」那枚链接改成 App 的玻璃按钮样式；配色由当前主题算好后传入 */
    fun backButton(context: Context, text: String, background: String, border: String): String =
        read(context, "back_button.js")
            .replace("__TEXT__", literal(text))
            .replace("__BACKGROUND__", literal(background))
            .replace("__BORDER__", literal(border))

    fun openHit(context: Context, kind: String, id: String, name: String): String =
        read(context, "open_hit.js")
            .replace("__KIND__", literal(kind))
            .replace("__ID__", literal(id))
            .replace("__NAME__", literal(name))

    /** JSON 字符串字面量就是合法的 JS 字符串字面量 */
    private fun literal(value: String): String =
        Json.encodeToString(String.serializer(), value)
}
