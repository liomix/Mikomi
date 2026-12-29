package com.liomix.mikomi.core.data.source.video.shared.support

import android.util.Base64
import java.net.URLDecoder
import org.json.JSONObject

/**
 * 站点播放器配置里的加密地址（macCMS 系的 `player_aaaa`）。
 *
 * 页面里形如 `var player_aaaa={"encrypt":2,"url":"JTY4..."}`：
 * `encrypt = 2` 先 base64 再 urlencode，`1` 纯 urlencode，其余当明文。
 * 对象里还嵌着 `vod_data` 子对象，所以先定位起点再做括号配对扫描，不用脆弱的单层正则。
 *
 * 解出来的不一定是媒体地址，也可能是下一跳播放页，由调用方决定怎么用。
 */
object PlayerConfig {

    /** 页面里的整份 `player_xxx` 配置对象（含 `url / from / encrypt` 等字段）；没有或不是合法 JSON 时为 null */
    fun config(html: String): JSONObject? =
        objectAt(html)?.let { runCatching { JSONObject(it) }.getOrNull() }

    /** 解出配置里的地址；页面没有该配置或解不出合法地址时返回 null */
    fun decode(html: String): String? {
        val config = config(html) ?: return null
        val raw = config.optString("url").trim()
        if (raw.isEmpty()) return null
        return decodeUrl(raw, config.optInt("encrypt", 0))?.takeIf { it.startsWith("http") }
    }

    /** 从 `player_xxx = {` 开始找配平的右花括号，跳过字符串里的括号与转义 */
    private fun objectAt(html: String): String? {
        val start = START.find(html)?.range?.last ?: return null
        var depth = 0
        var inString = false
        var escaped = false
        for (index in start until html.length) {
            val char = html[index]
            if (inString) {
                when {
                    escaped -> escaped = false
                    char == '\\' -> escaped = true
                    char == '"' -> inString = false
                }
                continue
            }
            when (char) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return html.substring(start, index + 1)
                }
            }
        }
        return null
    }

    private fun decodeUrl(raw: String, encrypt: Int): String? = runCatching {
        when (encrypt) {
            2 -> urlDecode(String(Base64.decode(raw, Base64.DEFAULT), Charsets.UTF_8))
            1 -> urlDecode(raw)
            else -> raw
        }
    }.getOrNull()

    private fun urlDecode(value: String): String = URLDecoder.decode(value, Charsets.UTF_8.name())

    private val START = Regex("""player_[A-Za-z0-9_]+\s*=\s*\{""")
}
