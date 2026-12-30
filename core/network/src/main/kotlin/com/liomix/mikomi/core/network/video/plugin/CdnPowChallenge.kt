package com.liomix.mikomi.core.network.video.plugin

import java.security.MessageDigest

/**
 * CDN 的 JS-PoW 验证（响应头 `x-cdn-challenge: js-pow`）：
 * 403 页面里带 `TS / SIG / DIFF / MODE`，找 nonce 使 `sha256(SIG + nonce)` 的十六进制以 DIFF 开头，
 * 把 `TS_MODE_nonce_SIG` 作为 `__cdn_pow` Cookie 交回去即可换到 `__cdn_verified` 会话。
 * 纯 CPU 计算，不依赖页面脚本；目前用于 libvio。
 */
internal object CdnPowChallenge {

    /** 解出 `__cdn_pow` 的 Cookie 值；页面里没有挑战参数时返回 null */
    fun solve(html: String): String? {
        val ts = stringVar(html, "TS") ?: return null
        val sig = stringVar(html, "SIG") ?: return null
        val diff = stringVar(html, "DIFF") ?: return null
        val mode = stringVar(html, "MODE") ?: return null
        val digest = MessageDigest.getInstance("SHA-256")
        for (nonce in 0 until MAX_NONCE) {
            val hash = digest.digest((sig + nonce).toByteArray(Charsets.UTF_8))
            if (hexPrefixMatches(hash, diff)) return "${ts}_${mode}_${nonce}_$sig"
        }
        return null
    }

    private fun stringVar(html: String, name: String): String? =
        Regex("""\b$name\s*=\s*"([^"]*)"""").find(html)
            ?.groupValues?.getOrNull(1)?.takeIf { it.isNotEmpty() }

    private fun hexPrefixMatches(hash: ByteArray, prefixHex: String): Boolean {
        if (prefixHex.length > hash.size * 2) return false
        val fullBytes = prefixHex.length / 2
        for (index in 0 until fullBytes) {
            val high = Character.digit(prefixHex[index * 2], 16)
            val low = Character.digit(prefixHex[index * 2 + 1], 16)
            if (high < 0 || low < 0) return false
            if ((hash[index].toInt() and 0xff) != (high shl 4 or low)) return false
        }
        if (prefixHex.length % 2 == 0) return true
        val high = Character.digit(prefixHex[prefixHex.length - 1], 16)
        return high >= 0 && ((hash[fullBytes].toInt() and 0xf0) ushr 4) == high
    }

    /** 站点挑战脚本给的尝试上限是期望次数的 32 倍（65536 * 32） */
    private const val MAX_NONCE = 65536 * 32
}
