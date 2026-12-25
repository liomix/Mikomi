package com.liomix.mikomi.core.network.video.plugin

import java.util.concurrent.CopyOnWriteArrayList
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * 插件源单次会话的内存 Cookie：页面阶段下发的短期 Cookie（防盗链 / 会话校验）
 * 要自动带到后续抓页与探流请求上；不落盘、跨进程也不共享，过期就重走页面。
 *
 * 挂载在 PageClient 的 OkHttpClient 上，所以抓页与探流共用同一份会话；
 * 交给 Media3 的 Cookie 由 [PageClient.probeStream] 写进返回的请求头里，不从这里外泄。
 */
internal class PageCookieJar : CookieJar {

    private val cookies = CopyOnWriteArrayList<Cookie>()

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val now = System.currentTimeMillis()
        cookies.forEach { incoming ->
            // 同名同域同路径的新值覆盖旧值：站点续期会话就是靠这个更新的
            this.cookies.removeAll {
                it.name == incoming.name && it.domain == incoming.domain && it.path == incoming.path
            }
            if (incoming.expiresAt > now) this.cookies += incoming
        }
        // 会话 Cookie 可能永不过期，按插入顺序丢掉最旧的一批，防止长驻进程无限增长
        while (this.cookies.size > MAX_COOKIES) {
            this.cookies.removeAt(0)
        }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        cookies.removeAll { it.expiresAt <= now }
        return cookies.filter { it.matches(url) }
    }

    /** 给 [url] 拼好的 `Cookie` 请求头；没有可用 Cookie 或地址不合法时为 null */
    fun headerFor(url: String): String? {
        val httpUrl = url.toHttpUrlOrNull() ?: return null
        val matched = loadForRequest(httpUrl)
        if (matched.isEmpty()) return null
        return matched.joinToString("; ") { "${it.name}=${it.value}" }
    }

    private companion object {
        const val MAX_COOKIES = 200
    }
}
