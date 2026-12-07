package com.local.geminiusage.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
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
import com.local.geminiusage.data.QuotaLevel
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.scraper.UsageScraper
import com.local.geminiusage.ui.theme.quotaStatusColor
import com.local.geminiusage.widget.WidgetUpdater
import kotlinx.coroutines.launch

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun UsageWebViewScreen(
    snapshot: UsageSnapshot,
    repository: UsageRepository
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var showInspector by remember { mutableStateOf(false) }
    var inspectorOutput by remember { mutableStateOf("") }
    var isPageLoading by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        QuotaSummaryCard(snapshot = snapshot)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    val wv = webViewRef ?: return@Button
                    CookieManager.getInstance().flush()
                    wv.evaluateJavascript(UsageScraper.EXTRACTION_JS) { raw ->
                        val parsed = UsageScraper.parseJsResult(raw)
                        scope.launch {
                            repository.saveScrapeResult(parsed)
                            WidgetUpdater.updateAllWidgets(context.applicationContext)
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Sync, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Test Scrape / Refresh")
            }

            IconButton(
                onClick = { webViewRef?.loadUrl(UsageScraper.USAGE_URL) }
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Reload usage page")
            }

            FilterChip(
                selected = showInspector,
                onClick = { showInspector = !showInspector },
                label = { Text("DOM") },
                leadingIcon = { Icon(Icons.Default.BugReport, contentDescription = null) }
            )
        }

        if (showInspector) {
            Surface(
                tonalElevation = 2.dp,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "DOM Inspector & Scraper Log",
                            style = MaterialTheme.typography.labelLarge
                        )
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
                                }
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy log")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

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
                            .heightIn(max = 170.dp)
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                    )
                }
            }
        }

        if (isPageLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        Surface(
            tonalElevation = 1.dp,
            shape = MaterialTheme.shapes.medium,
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
                        }

                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                isPageLoading = false
                                CookieManager.getInstance().flush()
                            }
                        }

                        loadUrl(UsageScraper.USAGE_URL)
                        webViewRef = this
                    }
                },
                onRelease = { webView ->
                    CookieManager.getInstance().flush()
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

@Composable
private fun QuotaSummaryCard(snapshot: UsageSnapshot) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Gemini Quotas",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Updated ${snapshot.formattedLastUpdated()} · ${snapshot.status.name.replace('_', ' ')}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuotaMiniBar(
                    label = "Session",
                    percent = snapshot.sessionRemainingPercent,
                    level = snapshot.sessionLevel,
                    resetText = snapshot.sessionResetCountdown,
                    modifier = Modifier.weight(1f)
                )
                QuotaMiniBar(
                    label = "Weekly",
                    percent = snapshot.weeklyRemainingPercent,
                    level = snapshot.weeklyLevel,
                    resetText = snapshot.weeklyResetCountdown,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun QuotaMiniBar(
    label: String,
    percent: Int?,
    level: QuotaLevel,
    resetText: String,
    modifier: Modifier = Modifier
) {
    val accent = quotaStatusColor(level)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = percent?.let { "$it% left" } ?: "--%",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }
        LinearProgressIndicator(
            progress = { (percent ?: 0) / 100f },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp),
            color = accent
        )
        Text(
            text = resetText.ifBlank { "Reset: --" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
