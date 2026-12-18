package com.liomix.mikomi.feature.map.web

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import com.liomix.mikomi.feature.map.data.MapSearchHit
import com.liomix.mikomi.feature.map.data.MapSearchPayload
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json

/**
 * 导航开始后抢注样式的几个时间点（毫秒）。
 *
 * 0 是先排进消息队列、等这一帧的导航真正起来；后面几档覆盖「文档解析出 head」的时机。
 * 站点那块加载浮层从出现到被摘掉可能只有几百毫秒，只靠 `onPageFinished` 一定错过。
 */
private val EARLY_INJECT_DELAYS_MILLIS = longArrayOf(0L, 120L, 320L, 700L)

/** 等地图画出来的轮询间隔：120ms 对一屏的等待无感，又不会像 16ms 那样反复跨 JSBridge */
private const val MAP_READY_POLL_MILLIS = 120L

/**
 * 「瓦片齐了」这条弱信号的宽限期：刚建图时瓦片队列是空的，`areTilesLoaded()` 会瞬间为真，
 * 不加宽限期就会出现「还没开始画就撤了遮罩」。
 */
private const val MAP_READY_TILES_GRACE_MILLIS = 2_500L

/**
 * 等地图的上限：超时就撤遮罩。宁可露出一点半成品，也不要让人对着转圈干等 ——
 * 弱网下瓦片可能几分钟才齐，可那不是「加载中」，是「地图能用但不好看」。
 */
private const val MAP_READY_TIMEOUT_MILLIS = 8_000L

/** 点击命中后回读相机状态的时间点：起飞有 60ms 延迟，脚本里的验收在 1.8s 收尾，要压在它之后 */
private const val DIAGNOSTIC_DELAY_MILLIS = 2_000L

private val JSON = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

/**
 * 巡礼地图的 WebView 容器。
 *
 * 只负责「什么时候注入、注入哪段、回包怎么解」：脚本内容全在 `scripts/`，这里不出现一行 JS。
 *
 * **刻意不碰窗口与渲染层**：WebView 就是一个普通的子 View，和 `AndroidView` 一起待在
 * Activity 窗口里，触摸、焦点、输入法全走系统原生那条路。曾经把它塞进 `VirtualDisplay`
 * 隔离过，代价是**键盘彻底用不了**（虚拟显示里没有 IME），地图页要搜片名，换不起。
 *
 * 设置对齐 flutter_inappwebview 的默认值：`loadWithOverviewMode`、`useWideViewPort`、
 * `textZoom = 100`；缩放必须关掉 —— 地图用 Canvas/WebGL 自己处理捏合，WebView 拦下来
 * 会让底图渲染错位。
 */
class MapWebView(
    context: Context,
    private val initialUrl: String,
    cached: WebView? = null,
) : FrameLayout(context) {

    /** 容器内的 WebView，创建后可用 */
    var webView: WebView? = null
        private set

    /** 容器被摘下后是否要重新发起一轮「等首帧」（缓存页挂回来时不需要） */
    var onLoadingChanged: (Boolean) -> Unit = {}

    /** 页面加载完成（`onPageFinished`）时回调，带上最终 URL */
    var onPageFinished: (WebView, String?) -> Unit = { _, _ -> }

    /**
     * 是否复用了已加载完成的缓存 WebView。
     * 刚建出来的页面要等地图真的画出来才撤遮罩；缓存页可以直接显示。
     */
    internal val hasCachedWebView: Boolean = cached != null

    /**
     * 轮询代次：每次导航自增。上一轮「等地图就绪」可能还在排队，新导航开始后必须让它作废，
     * 否则它一命中就会撤掉新页面的加载指示。
     */
    private var readyGeneration = 0

    /** 「最近更新」全量结果的页内缓存：列表不随输入变化，每次展开都重跑脚本没有意义 */
    private var cachedLatest = MapSearchPayload()

    /** 返回按钮的三项配色（文字 / 玻璃底 / 发丝边）；由页面按当前主题同步，变了才重注样式 */
    private var backText: String? = null
    private var backBackground: String? = null
    private var backBorder: String? = null

    /** 站点那排作品筛选圆头像的 CSS `top`（形如 `84.0px`）；由页面按搜索框底边实测同步 */
    private var bangumisListTop: String? = null

    init {
        val web = cached ?: createWebView(context)
        // 缓存命中时 WebView 可能仍挂在旧容器上，挂载前先摘下，否则 addView 抛
        // "The specified child already has a parent"
        (web.parent as? ViewGroup)?.removeView(web)
        addView(web, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        webView = web
        if (cached == null) {
            onLoadingChanged(true)
            web.loadUrl(initialUrl)
        } else {
            // 摘下来时暂停过（见 detachForCache），挂回来必须恢复：
            // 不恢复页面不跑定时器，地图不响应点击与缩放
            web.resumeTimers()
            web.onResume()
            // 缓存页的样式早就注入过；SPA 偶尔会重建 head，补一次不吃亏
            injectStyles(web)
        }
    }

    /** 停止加载并销毁 WebView（缓存不再复用时调用） */
    fun destroy() {
        webView?.let {
            it.stopLoading()
            (it.parent as? ViewGroup)?.removeView(it)
            it.destroy()
        }
        webView = null
    }

    /**
     * 把 WebView 从容器上摘下，交给 [com.liomix.mikomi.feature.map.data.MapCache] 持有，供下次进入复用。
     *
     * 摘下来还不够：实测 WebView 离开窗口后 **rAF 仍在跑**、`document.visibilityState`
     * 仍是 `visible`，mapbox 的渲染循环会每秒上百帧空转。所以必须显式
     * [WebView.onPause] + [WebView.pauseTimers]（后者是进程级的，目前只有这一个 WebView）。
     */
    fun detachForCache(): WebView? {
        val web = webView ?: return null
        web.onPause()
        web.pauseTimers()
        (web.parent as? ViewGroup)?.removeView(web)
        webView = null
        return web
    }

    /** 在页面里检索，返回作品 / 地标 / 城市三类混排的命中 */
    suspend fun search(keyword: String): MapSearchPayload =
        evaluate(MapScripts.search(context, keyword))

    /** 未输入时的「最近更新」：同一套回包结构，排序键从关键词换成站点的修改时间 */
    suspend fun latestHits(): MapSearchPayload {
        if (cachedLatest.ready && cachedLatest.hits.isNotEmpty()) return cachedLatest
        val payload = evaluate(MapScripts.latest(context))
        if (payload.ready) cachedLatest = payload
        return payload
    }

    /**
     * 打开一条命中：作品缩放到取景地范围、地标落到坐标、城市圈住该城市全部取景点。
     *
     * 按 [MapSearchHit.id] 在页面里现取对象，不用搜索时的下标（那份快照会过期）。
     *
     * @param onResult 注入脚本的返回值 + 2s 后回读的相机状态，仅调试包展示
     */
    fun openHit(hit: MapSearchHit, onResult: ((String?) -> Unit)? = null) {
        val view = webView ?: return
        val script = MapScripts.openHit(context, hit.kind, hit.id, hit.title)
        runCatching {
            view.evaluateJavascript(script) { raw ->
                if (onResult == null) return@evaluateJavascript
                // 同步拿到的只是「脚本走到哪一步」；相机是 60ms 后才起跑的，
                // 真有没有动起来要等脚本里的验收写完页内记录再取
                view.postDelayed({
                    runCatching {
                        view.evaluateJavascript("window.__mikomiFit || ''") { diagnostic ->
                            onResult("${raw.asText()} / ${diagnostic.asText()}")
                        }
                    }.onFailure { onResult("${raw.asText()} / diag-throw:${it.message}") }
                }, DIAGNOSTIC_DELAY_MILLIS)
            }
        }.onFailure { onResult?.invoke("throw:${it.message}") }
    }

    /**
     * 求值 + 解包。WebView 已销毁或页面处在不可求值状态时返回空包，不向调用方抛异常 ——
     * 搜索是随输入触发的，一次失败不该让界面停在「搜索中」。
     */
    private suspend fun evaluate(script: String): MapSearchPayload {
        val view = webView ?: return MapSearchPayload()
        return suspendCancellableCoroutine { continuation ->
            val dispatched = runCatching {
                view.evaluateJavascript(script) { raw ->
                    if (continuation.isActive) continuation.resume(parse(raw))
                }
            }
            // evaluateJavascript 自己抛了异常时回调不会再来了，必须在这里收尾，
            // 否则协程永久挂起（界面就一直转圈）
            if (dispatched.isFailure && continuation.isActive) {
                continuation.resume(MapSearchPayload())
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(context: Context): WebView = WebView(context).apply {
        // 保持默认渲染模式：LAYER_TYPE_SOFTWARE 会废掉 WebGL
        setLayerType(LAYER_TYPE_NONE, null)
        // 整棵子树退出无障碍树：WebView 会把页面 DOM 铺成可访问节点（上千部作品、数万个取景点），
        // TalkBack 逐条遍历的代价白付。地图页的可访问入口交给自绘的搜索框与底部指示器
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        WebView.setWebContentsDebuggingEnabled(context.isDebuggable())
        settings.apply {
            javaScriptEnabled = true
            javaScriptCanOpenWindowsAutomatically = false
            domStorageEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mediaPlaybackRequiresUserGesture = true
            loadWithOverviewMode = true
            useWideViewPort = true
            textZoom = 100
            setSupportZoom(false)
            setBuiltInZoomControls(false)
            setDisplayZoomControls(false)
            setSupportMultipleWindows(false)
        }
        // 禁掉长按文本选择菜单；输入框的键盘不受影响
        setOnLongClickListener { true }
        webChromeClient = WebChromeClient()
        webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                // 每次导航都重新盖住：加载指示的语义是「这一页还没画出来」，站内跳转同样要等
                readyGeneration++
                onLoadingChanged(true)
                // 站点那块「加载中」浮层在首屏数据到达后就被从 DOM 摘掉了，
                // 等 onPageFinished 时早就不在，所以从导航一开始就分几轮抢注
                for (delay in EARLY_INJECT_DELAYS_MILLIS) {
                    view.postDelayed({ injectStyles(view) }, delay)
                }
            }

            override fun onPageFinished(view: WebView, finishedUrl: String?) {
                injectStyles(view)
                // 这里**不**直接把 loading 置 false：HTML 到齐时地图还是空白的。
                // 站点原本用浅蓝启动页盖住这段空窗，启动页被我们藏了，就得自己接住
                awaitMapReady(view)
                this@MapWebView.onPageFinished(view, finishedUrl ?: view.url)
            }
        }
    }

    /**
     * 把「返回地图」链接改成当前主题的玻璃按钮样式。页面每次组合都会调，配色没变就跳过；
     * 配色变了才重注一次，不反复写 <style>。
     */
    fun updateBackButtonStyle(text: String, background: String, border: String) {
        if (backText == text && backBackground == background && backBorder == border) return
        backText = text
        backBackground = background
        backBorder = border
        webView?.let { injectBackButtonStyle(it) }
    }

    /**
     * 同步站点那排作品筛选圆头像的顶边：站点把它钉在 `top:54px`（按它自己的顶栏算的），
     * 会压在 App 自绘的搜索框上。位置由页面把搜索框底边量出来传进来，变了才重注样式。
     *
     * @param topDp 顶边距屏幕顶部的距离（dp，也就是 WebView 里的 CSS px）
     */
    fun updateBangumisListTop(topDp: Float) {
        val top = String.format(Locale.ROOT, "%.1fpx", topDp)
        if (bangumisListTop == top) return
        bangumisListTop = top
        webView?.let { injectOverlayStyle(it) }
    }

    private fun injectStyles(view: WebView) {
        injectOverlayStyle(view)
        injectBackButtonStyle(view)
    }

    private fun injectOverlayStyle(view: WebView) {
        runCatching { view.evaluateJavascript(MapScripts.hideOverlay(context, bangumisListTop), null) }
    }

    private fun injectBackButtonStyle(view: WebView) {
        val text = backText ?: return
        val background = backBackground ?: return
        val border = backBorder ?: return
        runCatching {
            view.evaluateJavascript(MapScripts.backButton(context, text, background, border), null)
        }
    }

    /**
     * 轮询「地图画出来没有」，画出来之后再撤加载指示。
     *
     * 为什么不在 `onPageFinished` 直接收：那是「文档下载完」，不是「地图能看」——
     * 站点还要在 JS 里再拉一次作品数据、等 mapbox 铺完首屏瓦片。
     *
     * 三道保险：`2` 立刻收；`1`（瓦片齐但 `loaded()` 还没转真）过了宽限期就收；
     * 整体超时强制收。页面卸载或又发起新导航时，这一轮静默作废（见 [readyGeneration]）。
     */
    private fun awaitMapReady(view: WebView, timeoutMillis: Long = MAP_READY_TIMEOUT_MILLIS) {
        val generation = readyGeneration
        val startedAt = SystemClock.uptimeMillis()
        val poll = object : Runnable {
            private val self = this
            override fun run() {
                if (view !== webView || generation != readyGeneration) return
                val elapsed = SystemClock.uptimeMillis() - startedAt
                if (elapsed >= timeoutMillis) {
                    onLoadingChanged(false)
                    return
                }
                runCatching {
                    view.evaluateJavascript(MapScripts.mapReady(context)) { raw ->
                        if (generation != readyGeneration) return@evaluateJavascript
                        val state = raw?.trim()?.trim('"')?.toIntOrNull() ?: 0
                        val tilesEnough = elapsed >= MAP_READY_TILES_GRACE_MILLIS
                        if (state >= 2 || (state == 1 && tilesEnough)) {
                            onLoadingChanged(false)
                        } else {
                            view.postDelayed(self, MAP_READY_POLL_MILLIS)
                        }
                    }
                }.onFailure {
                    // 求值本身失败（页面正在销毁等）：再给一次机会，别一次失败就永久转圈
                    view.postDelayed(self, MAP_READY_POLL_MILLIS)
                }
            }
        }
        view.postDelayed(poll, MAP_READY_POLL_MILLIS)
    }

    private fun parse(raw: String?): MapSearchPayload {
        if (raw.isNullOrBlank() || raw == "null") return MapSearchPayload()
        return runCatching { JSON.decodeFromString<MapSearchPayload>(raw) }
            .getOrElse { MapSearchPayload() }
    }

    /** `evaluateJavascript` 回的是 JSON 字符串字面量，去掉外层引号再给人看 */
    private fun String?.asText(): String =
        this?.trim().orEmpty().removeSurrounding("\"").replace("\\\"", "\"")

    private fun Context.isDebuggable(): Boolean =
        applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
}
