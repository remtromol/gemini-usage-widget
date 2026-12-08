package com.local.geminiusage.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.local.geminiusage.data.ScrapeResult
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.scraper.UsageScraper
import com.local.geminiusage.widget.WidgetUpdater
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Full-screen sign-in & live page modal.
 *
 * - Uses the host [Activity] context for WebView creation so Android Credential Manager / Passkey
 *   prompts can attach cleanly even inside a Compose [Dialog].
 * - Supports multi-window OAuth/SSO popups (`onCreateWindow` / `onCloseWindow`) stacked inside a
 *   shared [FrameLayout] with the same [CookieManager].
 * - Handles `intent://`, `fido://`, and external sign-in redirect schemes via
 *   `shouldOverrideUrlLoading` (with `browser_fallback_url` support) to avoid `ERR_UNKNOWN_URL_SCHEME`.
 * - Enables Passkey / WebAuthn sign-in via AndroidX WebKit when supported by the system WebView.
 * - Attaches [UsageScraper.INSTALL_OBSERVER_JS] so in [autoCloseOnSuccess] mode, the instant the
 *   user finishes Google Sign-In and quotas render on gemini.google.com/usage, the sheet saves
 *   the quotas, flushes cookies, updates all widgets, and closes automatically.
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun SignInWebViewDialog(
    snapshot: UsageSnapshot,
    repository: UsageRepository,
    autoCloseOnSuccess: Boolean,
    initialShowInspector: Boolean = false,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activityContext = remember(context) { context.findActivity() ?: context }
    val scope = rememberCoroutineScope()

    var containerRef by remember { mutableStateOf<FrameLayout?>(null) }
    var mainWebViewRef by remember { mutableStateOf<WebView?>(null) }
    val popupStack = remember { mutableListOf<WebView>() }

    var isPageLoading by remember { mutableStateOf(true) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var currentUrl by remember { mutableStateOf(UsageScraper.USAGE_URL) }
    var passkeySupported by remember { mutableStateOf(false) }
    var hasPopup by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(false) }
    var showInspector by remember { mutableStateOf(initialShowInspector) }
    var inspectorOutput by remember { mutableStateOf("") }
    val hasAutoClosed = remember { AtomicBoolean(false) }

    fun activeWebView(): WebView? = popupStack.lastOrNull() ?: mainWebViewRef

    fun syncNavState() {
        val active = activeWebView()
        hasPopup = popupStack.isNotEmpty()
        canGoBack = hasPopup || (active?.canGoBack() == true)
        active?.url?.takeIf { it.isNotBlank() }?.let { currentUrl = it }
    }

    fun closePopup(target: WebView?) {
        val popup = target ?: popupStack.lastOrNull() ?: return
        popupStack.remove(popup)
        containerRef?.removeView(popup)
        CookieManager.getInstance().flush()
        runCatching { popup.removeJavascriptInterface(UsageScraper.JS_BRIDGE_NAME) }
        popup.stopLoading()
        popup.loadUrl("about:blank")
        popup.destroy()
        syncNavState()
    }

    fun handleBackAction(): Boolean {
        val topPopup = popupStack.lastOrNull()
        if (topPopup != null) {
            if (topPopup.canGoBack()) {
                topPopup.goBack()
                syncNavState()
            } else {
                closePopup(topPopup)
            }
            return true
        }
        val mainWv = mainWebViewRef
        if (mainWv != null && mainWv.canGoBack()) {
            mainWv.goBack()
            syncNavState()
            return true
        }
        return false
    }

    fun handleLiveScrapeResult(parsed: ScrapeResult, triggeredAutomatically: Boolean) {
        if (parsed.status != SyncStatus.OK) {
            if (!triggeredAutomatically) {
                scope.launch {
                    repository.saveScrapeResult(parsed)
                    WidgetUpdater.updateAllWidgets(context.applicationContext)
                }
            }
            return
        }

        CookieManager.getInstance().flush()
        scope.launch {
            repository.saveScrapeResult(parsed)
            WidgetUpdater.updateAllWidgets(context.applicationContext)
            if (autoCloseOnSuccess && !showInspector && hasAutoClosed.compareAndSet(false, true)) {
                Toast.makeText(
                    context,
                    "Connected! Gemini quotas synced.",
                    Toast.LENGTH_SHORT
                ).show()
                onDismiss()
            } else if (!triggeredAutomatically) {
                Toast.makeText(context, "Quotas refreshed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun configureWebView(wv: WebView, isPopup: Boolean) {
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(wv, true)

        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            loadWithOverviewMode = true
            useWideViewPort = true
            userAgentString = UsageScraper.sanitizeUserAgent(userAgentString)
            val supported = UsageScraper.enablePasskeySupportIfAvailable(this)
            if (!isPopup) {
                passkeySupported = supported
            }
        }

        wv.addJavascriptInterface(
            object {
                @JavascriptInterface
                fun onScrapeJson(rawJson: String?) {
                    if (rawJson.isNullOrBlank()) return
                    val parsed = UsageScraper.parseJsResult(rawJson)
                    if (parsed.status == SyncStatus.OK) {
                        handleLiveScrapeResult(parsed, triggeredAutomatically = true)
                    }
                }
            },
            UsageScraper.JS_BRIDGE_NAME
        )

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (view === activeWebView()) {
                    loadProgress = newProgress.coerceIn(0, 100)
                    isPageLoading = newProgress in 1..99
                }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val hostContainer = containerRef ?: return false
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false

                val popup = WebView(activityContext)
                configureWebView(popup, isPopup = true)
                popupStack.add(popup)
                hostContainer.addView(
                    popup,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                isPageLoading = true
                loadProgress = 10
                syncNavState()

                transport.webView = popup
                resultMsg.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView?) {
                if (window != null && popupStack.contains(window)) {
                    closePopup(window)
                }
            }
        }

        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return false
                return handleExternalOrIntentNavigation(activityContext, view, uri)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                if (view === activeWebView()) {
                    isPageLoading = true
                    loadProgress = 15
                    if (!url.isNullOrBlank()) {
                        currentUrl = url
                    }
                    syncNavState()
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (view === activeWebView()) {
                    isPageLoading = false
                    loadProgress = 100
                    if (!url.isNullOrBlank()) {
                        currentUrl = url
                    }
                    syncNavState()
                }
                CookieManager.getInstance().flush()
                view?.evaluateJavascript(UsageScraper.INSTALL_OBSERVER_JS, null)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true && view === activeWebView()) {
                    isPageLoading = false
                    val desc = error?.description?.toString().orEmpty()
                    if (desc.isNotBlank() && !desc.contains("ERR_ABORTED", ignoreCase = true)) {
                        Toast.makeText(
                            context,
                            "Page load error: $desc",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    }

    Dialog(
        onDismissRequest = {
            if (!handleBackAction()) {
                onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Bar
                Surface(
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (canGoBack) {
                                IconButton(onClick = { handleBackAction() }) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = if (hasPopup) "Close popup" else "Back"
                                    )
                                }
                            } else {
                                IconButton(onClick = onDismiss) {
                                    Icon(Icons.Default.Close, contentDescription = "Close")
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        hasPopup -> "Google Sign-In Window"
                                        autoCloseOnSuccess && !showInspector -> "Sign in to Google Gemini"
                                        else -> "Live Usage Page & Inspector"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = when {
                                            hasPopup -> currentUrl.removePrefix("https://").take(38)
                                            autoCloseOnSuccess && !showInspector -> "Auto-closes once quotas load"
                                            else -> currentUrl.removePrefix("https://").take(38)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    if (passkeySupported) {
                                        Icon(
                                            imageVector = Icons.Default.Key,
                                            contentDescription = "Passkeys enabled",
                                            modifier = Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = {
                                    isPageLoading = true
                                    val active = activeWebView()
                                    if (hasPopup && active != null) {
                                        active.reload()
                                    } else {
                                        mainWebViewRef?.loadUrl(UsageScraper.USAGE_URL)
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Reload")
                            }

                            if (canGoBack) {
                                IconButton(onClick = onDismiss) {
                                    Icon(Icons.Default.Close, contentDescription = "Close sign-in")
                                }
                            } else {
                                FilterChip(
                                    selected = showInspector,
                                    onClick = { showInspector = !showInspector },
                                    label = { Text("DOM") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.BugReport,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }

                        if (isPageLoading) {
                            if (loadProgress in 1..99) {
                                LinearProgressIndicator(
                                    progress = { loadProgress / 100f },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }

                // Optional DOM Inspector Drawer
                if (showInspector) {
                    Surface(
                        tonalElevation = 3.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = {
                                        val wv = activeWebView() ?: return@Button
                                        CookieManager.getInstance().flush()
                                        wv.evaluateJavascript(UsageScraper.EXTRACTION_JS) { raw ->
                                            handleLiveScrapeResult(
                                                UsageScraper.parseJsResult(raw),
                                                triggeredAutomatically = false
                                            )
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Extract Now")
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            activeWebView()?.evaluateJavascript(UsageScraper.DOM_INSPECTOR_JS) { raw ->
                                                inspectorOutput = UsageScraper.decodeJsString(raw)
                                            }
                                        }
                                    ) {
                                        Text("Inspect DOM")
                                    }
                                    IconButton(
                                        onClick = {
                                            val combined = buildString {
                                                appendLine("=== Last Scrape ===")
                                                appendLine(snapshot.debugLog.ifBlank { "(none)" })
                                                if (inspectorOutput.isNotBlank()) {
                                                    appendLine()
                                                    appendLine("=== DOM Snapshot ===")
                                                    appendLine(inspectorOutput)
                                                }
                                            }
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("Gemini Debug Log", combined))
                                            Toast.makeText(context, "Copied debug log", Toast.LENGTH_SHORT).show()
                                        }
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy log")
                                    }
                                }
                            }

                            val logText = buildString {
                                appendLine("Last Scrape:")
                                appendLine(snapshot.debugLog.ifBlank { "(no scrape run yet)" })
                                if (inspectorOutput.isNotBlank()) {
                                    appendLine()
                                    appendLine("DOM Snapshot:")
                                    appendLine(inspectorOutput)
                                }
                            }

                            Text(
                                text = logText,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 160.dp)
                                    .verticalScroll(rememberScrollState())
                                    .horizontalScroll(rememberScrollState())
                            )
                        }
                    }
                }

                // Embedded WebView Host (supports stacked OAuth/SSO popup WebViews + Passkeys)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = {
                            val container = FrameLayout(activityContext)
                            containerRef = container

                            val mainWebView = WebView(activityContext)
                            configureWebView(mainWebView, isPopup = false)
                            container.addView(
                                mainWebView,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                            mainWebViewRef = mainWebView
                            mainWebView.loadUrl(UsageScraper.USAGE_URL)
                            container
                        },
                        onRelease = { container ->
                            CookieManager.getInstance().flush()
                            popupStack.toList().forEach { popup ->
                                container.removeView(popup)
                                runCatching { popup.removeJavascriptInterface(UsageScraper.JS_BRIDGE_NAME) }
                                popup.stopLoading()
                                popup.loadUrl("about:blank")
                                popup.destroy()
                            }
                            popupStack.clear()

                            mainWebViewRef?.let { mainWv ->
                                container.removeView(mainWv)
                                runCatching { mainWv.removeJavascriptInterface(UsageScraper.JS_BRIDGE_NAME) }
                                mainWv.stopLoading()
                                mainWv.loadUrl("about:blank")
                                mainWv.destroy()
                            }
                            mainWebViewRef = null
                            if (containerRef === container) {
                                containerRef = null
                            }
                        }
                    )
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun handleExternalOrIntentNavigation(
    context: Context,
    view: WebView?,
    uri: Uri
): Boolean {
    val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
    if (scheme.isBlank() ||
        scheme == "http" ||
        scheme == "https" ||
        scheme == "about" ||
        scheme == "javascript" ||
        scheme == "blob" ||
        scheme == "data"
    ) {
        return false
    }

    if (scheme == "intent") {
        return try {
            val intent = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                component = null
                selector = null
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            try {
                context.startActivity(intent)
                true
            } catch (_: ActivityNotFoundException) {
                val fallbackUrl = intent.getStringExtra("browser_fallback_url")
                if (!fallbackUrl.isNullOrBlank() &&
                    (fallbackUrl.startsWith("https://", ignoreCase = true) ||
                        fallbackUrl.startsWith("http://", ignoreCase = true))
                ) {
                    view?.loadUrl(fallbackUrl)
                } else {
                    Toast.makeText(
                        context,
                        "No app available to handle this sign-in redirect",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                true
            }
        } catch (_: Exception) {
            true
        }
    }

    return try {
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        Toast.makeText(
            context,
            "Unable to open $scheme link",
            Toast.LENGTH_SHORT
        ).show()
        true
    }
}
