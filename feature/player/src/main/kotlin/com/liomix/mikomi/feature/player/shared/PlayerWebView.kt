package com.liomix.mikomi.feature.player.shared

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * 藏在画面区里的不可见 WebView：让站点播放器自己跑起来，在网络层与页面脚本两处截流。
 *
 * 必须 `alpha = 0` 而不是 INVISIBLE：后者会让 Chromium 认为页面不可见而暂停计时器与渲染；
 * mediaPlaybackRequiresUserGesture 必须关，否则自动播放被拦、媒体请求不会发出来。
 * 只用桌面 UA（由调用方传入），移动 UA 会被这类站点 302 到下载页。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun PlayerWebView(
    pageUrl: String,
    userAgent: String,
    isNetworkCandidate: (url: String, headers: Map<String, String>) -> Boolean,
    onNetworkCandidate: (url: String, headers: Map<String, String>, cookie: String?) -> Unit,
    onPageCandidate: (url: String, cookie: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val filterNow = rememberUpdatedState(isNetworkCandidate)
    val networkNow = rememberUpdatedState(onNetworkCandidate)
    val pageNow = rememberUpdatedState(onPageCandidate)

    AndroidView(
        factory = { context ->
            val view = WebView(context).apply {
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    setSupportZoom(true)
                    builtInZoomControls = false
                    displayZoomControls = false
                    userAgentString = userAgent
                }
                setBackgroundColor(AndroidColor.BLACK)
                alpha = 0f
                isEnabled = false
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest,
                    ): WebResourceResponse? {
                        if (request.isForMainFrame) return null
                        val target = request.url.toString()
                        val headers = request.requestHeaders.orEmpty()
                        if (!filterNow.value(target, headers)) return null
                        val cookie = runCatching { CookieManager.getInstance().getCookie(target) }.getOrNull()
                        view.post { networkNow.value(target, headers, cookie) }
                        return null
                    }

                    override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                        view.evaluateJavascript(SNIFF_HOOK_JS, null)
                        view.evaluateJavascript(MUTE_JS, null)
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        view.evaluateJavascript(SNIFF_HOOK_JS, null)
                        view.evaluateJavascript(MUTE_JS, null)
                    }
                }
                webChromeClient = WebChromeClient()
                addJavascriptInterface(
                    WebSniffBridge { reported ->
                        this@apply.post {
                            val cookie = runCatching {
                                CookieManager.getInstance().getCookie(reported)
                            }.getOrNull()
                            pageNow.value(reported, cookie)
                        }
                    },
                    SNIFF_BRIDGE,
                )
                loadUrl(pageUrl)
            }
            view
        },
        onRelease = { view ->
            view.removeJavascriptInterface(SNIFF_BRIDGE)
            view.stopLoading()
            view.loadUrl("about:blank")
            view.destroy()
        },
        modifier = modifier,
    )
}
