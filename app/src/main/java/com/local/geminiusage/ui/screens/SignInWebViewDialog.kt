package com.local.geminiusage.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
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
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Full-screen sign-in & live page modal.
 *
 * - Enables Passkey / WebAuthn sign-in via AndroidX WebKit when supported by the system WebView.
 * - Attaches UsageScraper.INSTALL_OBSERVER_JS so in [autoCloseOnSuccess] mode, the instant the
 *   user finishes Google Sign-In and quotas render on gemini.google.com/usage, the sheet saves
 *   the quotas, flushes cookies, updates all 5 widget variants, and closes automatically.
 * - In Inspector mode ([autoCloseOnSuccess] = false), keeps the sheet open with DOM tools.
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
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isPageLoading by remember { mutableStateOf(true) }
    var currentUrl by remember { mutableStateOf(UsageScraper.USAGE_URL) }
    var passkeySupported by remember { mutableStateOf(false) }
    var showInspector by remember { mutableStateOf(initialShowInspector) }
    var inspectorOutput by remember { mutableStateOf("") }
    val hasAutoClosed = remember { AtomicBoolean(false) }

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

    Dialog(
        onDismissRequest = onDismiss,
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
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Default.Close, contentDescription = "Close")
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (autoCloseOnSuccess && !showInspector) {
                                        "Sign in to Google Gemini"
                                    } else {
                                        "Live Usage Page & Inspector"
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
                                        text = if (autoCloseOnSuccess && !showInspector) {
                                            "Auto-closes once quotas load"
                                        } else {
                                            currentUrl.removePrefix("https://").take(38)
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
                                    webViewRef?.loadUrl(UsageScraper.USAGE_URL)
                                }
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Reload")
                            }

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

                        if (isPageLoading) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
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
                                        val wv = webViewRef ?: return@Button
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
                                            webViewRef?.evaluateJavascript(UsageScraper.DOM_INSPECTOR_JS) { raw ->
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
                                            clipboard.setText(AnnotatedString(combined))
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

                // Embedded WebView with Passkeys + MutationObserver Bridge
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                val cm = CookieManager.getInstance()
                                cm.setAcceptCookie(true)
                                cm.setAcceptThirdPartyCookies(this, true)

                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    databaseEnabled = true
                                    userAgentString = UsageScraper.sanitizeUserAgent(userAgentString)
                                    passkeySupported = UsageScraper.enablePasskeySupportIfAvailable(this)
                                }

                                addJavascriptInterface(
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

                                webChromeClient = WebChromeClient()
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        isPageLoading = false
                                        if (!url.isNullOrBlank()) {
                                            currentUrl = url
                                        }
                                        CookieManager.getInstance().flush()
                                        view?.evaluateJavascript(UsageScraper.INSTALL_OBSERVER_JS, null)
                                    }
                                }

                                loadUrl(UsageScraper.USAGE_URL)
                                webViewRef = this
                            }
                        },
                        onRelease = { webView ->
                            CookieManager.getInstance().flush()
                            runCatching { webView.removeJavascriptInterface(UsageScraper.JS_BRIDGE_NAME) }
                            webView.stopLoading()
                            webView.destroy()
                            if (webViewRef === webView) {
                                webViewRef = null
                            }
                        }
                    )
                }
            }
        }
    }
}
