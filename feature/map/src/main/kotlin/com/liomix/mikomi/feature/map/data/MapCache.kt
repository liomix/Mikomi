package com.liomix.mikomi.feature.map.data

import android.content.Context
import android.webkit.WebView
import com.liomix.mikomi.feature.map.web.MapWebView

/**
 * 地图页的 WebView 单实例缓存：从别的页面切回巡礼，不该重新加载一次地图。
 *
 * 只留「一个 WebView」这件事本身 —— 预热、跨页复用容器那套复杂度不在这里：
 * 现在没有「首页停留时预热」的调用方，先按需创建、离开时挂起保留。
 *
 * 全部方法都在主线程调用（WebView 的硬约束）。
 */
internal object MapCache {

    private var cached: WebView? = null

    /** 取一个容器；有缓存就把旧 WebView 挂进去，没有就新建并发起加载 */
    fun acquire(context: Context, url: String): MapWebView {
        val reuse = cached
        cached = null
        return MapWebView(context, url, reuse)
    }

    /** 页面离开：容器丢弃，WebView 本体留下（[MapWebView.detachForCache] 已挂起它） */
    fun release(webView: WebView?) {
        cached = webView
    }
}
