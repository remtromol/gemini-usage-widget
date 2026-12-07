package com.local.geminiusage.scraper

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.local.geminiusage.data.ScrapeResult
import com.local.geminiusage.data.SyncStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayInputStream
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Event-driven offscreen WebView fallback scraper.
 *
 * Improvements over legacy polling:
 * 1. Injects a MutationObserver + @JavascriptInterface push bridge so results resolve the exact
 *    millisecond quota DOM nodes render (typically 1.5–3s instead of waiting out fixed 1.5s loops).
 * 2. Blocks heavy non-essential subresources (fonts, media, images, tracking) via shouldInterceptRequest
 *    to minimize RAM, bandwidth, and CPU during background hydration.
 * 3. Immediately short-circuits if redirected to accounts.google.com / ServiceLogin.
 */
class OffscreenWebViewScraper(private val context: Context) {

    private companion object {
        val BLOCKED_EXTENSIONS = listOf(".woff2", ".woff", ".ttf", ".otf", ".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg", ".mp4", ".webm")
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    suspend fun scrape(): ScrapeResult = withContext(Dispatchers.Main) {
        val webView = WebView(context.applicationContext)
        val resultDeferred = CompletableDeferred<ScrapeResult>()
        val pageFinished = CompletableDeferred<Boolean>()
        var mainFrameError: String? = null

        val bridge = object {
            @JavascriptInterface
            fun onScrapeJson(rawJson: String?) {
                if (rawJson.isNullOrBlank() || resultDeferred.isCompleted) return
                val parsed = UsageScraper.parseJsResult(rawJson)
                if (parsed.status == SyncStatus.OK || parsed.status == SyncStatus.SIGN_IN_REQUIRED) {
                    resultDeferred.complete(parsed)
                }
            }
        }

        try {
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(webView, true)

            webView.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadsImagesAutomatically = false
                blockNetworkImage = true
                userAgentString = UsageScraper.sanitizeUserAgent(userAgentString)
            }

            webView.addJavascriptInterface(bridge, UsageScraper.JS_BRIDGE_NAME)

            webView.webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    val low = url?.lowercase(Locale.US).orEmpty()
                    if (low.contains("accounts.google.com") || low.contains("servicelogin") || low.contains("/signin")) {
                        if (!resultDeferred.isCompleted) {
                            resultDeferred.complete(
                                ScrapeResult(
                                    status = SyncStatus.SIGN_IN_REQUIRED,
                                    sessionRemainingPercent = null,
                                    sessionResetCountdown = "",
                                    weeklyRemainingPercent = null,
                                    weeklyResetCountdown = "",
                                    rawDebugSummary = "Status: SIGN_IN_REQUIRED (matchedBy: webview-auth-redirect)\nURL: $url"
                                )
                            )
                        }
                    }
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val path = request?.url?.path?.lowercase(Locale.US).orEmpty()
                    if (BLOCKED_EXTENSIONS.any { path.endsWith(it) }) {
                        return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (!pageFinished.isCompleted) {
                        pageFinished.complete(true)
                    }
                    view?.evaluateJavascript(UsageScraper.INSTALL_OBSERVER_JS, null)
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        mainFrameError = error?.description?.toString() ?: "Network error"
                        if (!pageFinished.isCompleted) {
                            pageFinished.complete(false)
                        }
                    }
                }
            }

            webView.loadUrl(UsageScraper.USAGE_URL)

            // Wait for either instant bridge resolution or initial page finish
            val loaded = withTimeoutOrNull(18_000L) {
                val waiter = launch {
                    val r = resultDeferred.await()
                    if (!pageFinished.isCompleted) pageFinished.complete(r.status == SyncStatus.OK)
                }
                val ok = pageFinished.await()
                waiter.cancel()
                ok
            } ?: false

            if (resultDeferred.isCompleted) {
                cookieManager.flush()
                return@withContext resultDeferred.await()
            }

            if (!loaded && mainFrameError != null) {
                return@withContext ScrapeResult(
                    status = SyncStatus.NETWORK_ERROR,
                    sessionRemainingPercent = null,
                    sessionResetCountdown = "",
                    weeklyRemainingPercent = null,
                    weeklyResetCountdown = "",
                    rawDebugSummary = "Background WebView failed to load: $mainFrameError"
                )
            }

            // Ensure observer is installed and race the push bridge against lightweight backup checks
            webView.evaluateJavascript(UsageScraper.INSTALL_OBSERVER_JS, null)

            val pushedResult = withTimeoutOrNull(11_000L) {
                val backupPoller = launch {
                    repeat(5) { attempt ->
                        delay(if (attempt == 0) 650L else 1_800L)
                        if (!resultDeferred.isCompleted) {
                            val raw = evaluateJs(webView, UsageScraper.EXTRACTION_JS)
                            val parsed = UsageScraper.parseJsResult(raw)
                            if (parsed.status == SyncStatus.OK || parsed.status == SyncStatus.SIGN_IN_REQUIRED) {
                                resultDeferred.complete(parsed)
                            }
                        }
                    }
                }
                val res = resultDeferred.await()
                backupPoller.cancel()
                res
            }

            if (pushedResult != null) {
                cookieManager.flush()
                return@withContext pushedResult
            }

            val finalRaw = evaluateJs(webView, UsageScraper.EXTRACTION_JS)
            val finalParsed = UsageScraper.parseJsResult(finalRaw)
            cookieManager.flush()
            finalParsed
        } finally {
            runCatching { webView.removeJavascriptInterface(UsageScraper.JS_BRIDGE_NAME) }
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.clearHistory()
            webView.destroy()
        }
    }

    private suspend fun evaluateJs(webView: WebView, script: String): String? =
        suspendCancellableCoroutine { cont ->
            webView.evaluateJavascript(script) { result ->
                if (cont.isActive) cont.resume(result)
            }
        }
}
