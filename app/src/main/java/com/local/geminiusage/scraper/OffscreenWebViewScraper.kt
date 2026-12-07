package com.local.geminiusage.scraper

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.local.geminiusage.data.ScrapeResult
import com.local.geminiusage.data.SyncStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class OffscreenWebViewScraper(private val context: Context) {

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun scrape(): ScrapeResult = withContext(Dispatchers.Main) {
        val webView = WebView(context.applicationContext)
        val pageFinished = CompletableDeferred<Boolean>()
        var mainFrameError: String? = null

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

            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    if (!pageFinished.isCompleted) {
                        pageFinished.complete(true)
                    }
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

            val loaded = withTimeoutOrNull(20_000L) { pageFinished.await() } ?: false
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

            var lastResult = ScrapeResult(
                status = SyncStatus.PARSE_ERROR,
                sessionRemainingPercent = null,
                sessionResetCountdown = "",
                weeklyRemainingPercent = null,
                weeklyResetCountdown = "",
                rawDebugSummary = "Timed out waiting for usage element."
            )

            repeat(8) { attempt ->
                delay(if (attempt == 0) 1_200L else 1_500L)
                val raw = evaluateJs(webView, UsageScraper.EXTRACTION_JS)
                lastResult = UsageScraper.parseJsResult(raw)
                if (lastResult.status == SyncStatus.OK || lastResult.status == SyncStatus.SIGN_IN_REQUIRED) {
                    cookieManager.flush()
                    return@withContext lastResult
                }
            }

            cookieManager.flush()
            lastResult
        } finally {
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
