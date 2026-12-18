package com.liomix.mikomi.core.network.mirror

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * 一条「规范地址前缀 → 镜像地址前缀」的换源规则：两边的相对路径一一对应。
 *
 * 例如规范前缀 `https://liomix.github.io/Mikomi-Res/` 配镜像前缀
 * `https://cdn.jsdmirror.com/gh/liomix/Mikomi-Res@main/`：
 * `…/carousel/img/1.jpg` 会被换写到镜像的同一相对路径，`carousel.json` 同理。
 *
 * 只做字符串级前缀换写，不关心业务；其他仓库/资源以后加一条规则即可复用。
 */
class ResourceMirror(
    val canonicalBase: String,
    val mirrorBase: String,
) {
    private val canonical = canonicalBase.toHttpUrl()
    private val mirror = mirrorBase.toHttpUrl()

    /**
     * 把规范域名下的资源 URL 换成镜像 URL；不属于本规则前缀的返回 null（原样直连）。
     *
     * 查询参数原样保留，路径大小写与编码不变。
     */
    fun rewriteToMirror(url: HttpUrl): HttpUrl? {
        if (url.scheme != canonical.scheme || url.host != canonical.host || url.port != canonical.port) {
            return null
        }
        val canonicalPath = canonical.encodedPath
        if (!url.encodedPath.startsWith(canonicalPath)) return null
        val relativePath = url.encodedPath.removePrefix(canonicalPath)
        return mirror.newBuilder()
            .encodedPath(mirror.encodedPath + relativePath)
            .encodedQuery(url.encodedQuery)
            .build()
    }
}

/**
 * 默认镜像清单（实测后定的默认值）。
 *
 * 2026-12-19 本机非代理直连实测（`carousel.json` / 1.17MB 轮播图）：
 * - **cdn.jsdmirror.com**：命中后 40ms / 244ms（首次回源约 1.1s / 1.4s）—— 选为默认镜像
 * - GitHub Pages 直连：250ms / 600ms（也是最终回源地址）
 * - gcore.jsdelivr.net：558ms / 2.0~2.9s
 * - fastly.jsdelivr.net：JSON 233ms，但大图 301 到 raw.githubusercontent 后连接被重置，不可全量使用
 * - ghproxy.net / gh-proxy.com / statically / githack / moeyy / llkk 等：超时或返回 HTML
 *
 * 镜像只是传输加速，规范来源仍是 GitHub 仓库；镜像失败时
 * [MirrorInterceptor] 会自动回源到规范地址。
 */
object ResourceMirrorDefaults {
    val mikomiRes = ResourceMirror(
        canonicalBase = "https://liomix.github.io/Mikomi-Res/",
        mirrorBase = "https://cdn.jsdmirror.com/gh/liomix/Mikomi-Res@main/",
    )

    val all: List<ResourceMirror> = listOf(mikomiRes)
}
