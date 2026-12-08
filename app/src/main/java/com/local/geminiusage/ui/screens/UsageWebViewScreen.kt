package com.local.geminiusage.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.local.geminiusage.data.QuotaLevel
import com.local.geminiusage.data.RiskLevel
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageAnalytics
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.data.WindowForecast
import com.local.geminiusage.data.WindowKind
import com.local.geminiusage.scraper.HttpFastPathScraper
import com.local.geminiusage.scraper.LocalUsageFetcher
import com.local.geminiusage.ui.theme.quotaStatusColor
import com.local.geminiusage.ui.theme.riskStatusColor
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Clean native Compose Usage Dashboard featuring side-by-side horizontal alignment
 * for Session (5h window) and Weekly (7d window) quotas and their live forecasts.
 */
@Composable
fun UsageWebViewScreen(
    snapshot: UsageSnapshot,
    repository: UsageRepository,
    showUsedPercent: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isSyncing by remember { mutableStateOf(false) }
    var showLoginModal by remember { mutableStateOf(false) }
    var modalAutoClose by remember { mutableStateOf(true) }
    var modalShowInspector by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(false) }

    val hasSessionCookies = remember(snapshot.lastUpdatedMillis, snapshot.status, showLoginModal) {
        HttpFastPathScraper.hasGoogleSessionCookies()
    }
    val needsSignIn = snapshot.status == SyncStatus.SIGN_IN_REQUIRED ||
        (snapshot.status == SyncStatus.NEVER_SYNCED && !hasSessionCookies)

    val now = System.currentTimeMillis()
    val (sessionForecast, weeklyForecast) = remember(snapshot, now) {
        val session = snapshot.sessionRemainingPercent?.let {
            UsageAnalytics.compute(
                kind = WindowKind.SESSION,
                remainingPercent = it,
                resetsAtMillis = snapshot.sessionResetsAtMillis,
                samples = snapshot.sessionHistory,
                nowMillis = now
            )
        }
        val weekly = snapshot.weeklyRemainingPercent?.let {
            UsageAnalytics.compute(
                kind = WindowKind.WEEKLY,
                remainingPercent = it,
                resetsAtMillis = snapshot.weeklyResetsAtMillis,
                samples = snapshot.weeklyHistory,
                nowMillis = now
            )
        }
        session to weekly
    }

    if (showLoginModal) {
        SignInWebViewDialog(
            snapshot = snapshot,
            repository = repository,
            autoCloseOnSuccess = modalAutoClose,
            initialShowInspector = modalShowInspector,
            onDismiss = { showLoginModal = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Gemini Quotas",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Updated ${snapshot.formattedLastUpdated()} · Every ${snapshot.syncIntervalMinutes}m",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            StatusBadge(status = snapshot.status, hasCookies = hasSessionCookies)
        }

        // Sign-In Banner when disconnected
        if (needsSignIn) {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Connect Your Google Session",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Text(
                        text = "Sign in once to gemini.google.com (supports Passkeys) — the sheet auto-closes as soon as your Session & Weekly quotas appear, or import cookies directly in Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Button(
                        onClick = {
                            modalAutoClose = true
                            modalShowInspector = false
                            showLoginModal = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AccountCircle, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign In to Google Gemini")
                    }
                }
            }
        }

        // Side-by-Side Horizontal Row: Session Quota | Weekly Quota
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HorizontalQuotaCard(
                title = "Session",
                windowTag = "5h rolling",
                percent = snapshot.sessionRemainingPercent,
                level = snapshot.sessionLevel,
                resetText = snapshot.sessionResetCountdown,
                showUsedPercent = showUsedPercent,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )

            HorizontalQuotaCard(
                title = "Weekly",
                windowTag = "7d cap",
                percent = snapshot.weeklyRemainingPercent,
                level = snapshot.weeklyLevel,
                resetText = snapshot.weeklyResetCountdown,
                showUsedPercent = showUsedPercent,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }

        // Side-by-Side Horizontal Forecast Cards: Session Pace | Weekly Pace
        if (sessionForecast != null || weeklyForecast != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MiniWindowForecastCard(
                    title = "Session Pace",
                    forecast = sessionForecast,
                    resetText = snapshot.sessionResetCountdown,
                    nowMillis = now,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                MiniWindowForecastCard(
                    title = "Weekly Pace",
                    forecast = weeklyForecast,
                    resetText = snapshot.weeklyResetCountdown,
                    nowMillis = now,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }

        // Action Row: Sync Now + Open Live Page / Re-authenticate
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    if (isSyncing) return@Button
                    isSyncing = true
                    scope.launch {
                        try {
                            val res = LocalUsageFetcher.syncAndPersist(context, repository)
                            when (res.status) {
                                SyncStatus.OK -> Toast.makeText(
                                    context,
                                    "Quotas synced locally",
                                    Toast.LENGTH_SHORT
                                ).show()
                                SyncStatus.SIGN_IN_REQUIRED -> {
                                    Toast.makeText(
                                        context,
                                        "Session expired — please sign in",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    modalAutoClose = true
                                    modalShowInspector = false
                                    showLoginModal = true
                                }
                                else -> Toast.makeText(
                                    context,
                                    "Sync status: ${res.status}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        } finally {
                            isSyncing = false
                        }
                    }
                },
                enabled = !isSyncing,
                modifier = Modifier.weight(1f)
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Syncing…")
                } else {
                    Icon(Icons.Default.Sync, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sync Now")
                }
            }

            OutlinedButton(
                onClick = {
                    modalAutoClose = needsSignIn
                    modalShowInspector = false
                    showLoginModal = true
                }
            ) {
                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (needsSignIn) "Sign In" else "Live Page")
            }
        }

        // Collapsible Diagnostics & Fetch Method Footer
        Surface(
            tonalElevation = 1.dp,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = detectFetchEngineLabel(snapshot.debugLog),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { showDiagnostics = !showDiagnostics }) {
                            Text(if (showDiagnostics) "Hide Log" else "Diagnostics")
                        }
                        IconButton(
                            onClick = {
                                modalAutoClose = false
                                modalShowInspector = true
                                showLoginModal = true
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.BugReport,
                                contentDescription = "Open DOM Inspector",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = showDiagnostics) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Last Local Scrape Summary",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(
                                        ClipData.newPlainText(
                                            "Gemini Scrape Log",
                                            snapshot.debugLog.ifBlank { "(empty)" }
                                        )
                                    )
                                    Toast.makeText(context, "Copied scrape log", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "Copy log",
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }

                        Text(
                            text = snapshot.debugLog.ifBlank { "(no sync run yet)" },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 140.dp)
                                .horizontalScroll(rememberScrollState())
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HorizontalQuotaCard(
    title: String,
    windowTag: String,
    percent: Int?,
    level: QuotaLevel,
    resetText: String,
    showUsedPercent: Boolean = false,
    modifier: Modifier = Modifier
) {
    val accent = quotaStatusColor(level)
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val usedPercent = percent?.let { (100 - it).coerceIn(0, 100) }
    val displayValue = if (showUsedPercent) usedPercent else percent
    val sweepAngle = ((displayValue ?: 0).coerceIn(0, 100) / 100f) * 360f

    ElevatedCard(
        modifier = modifier,
        colors = CardDefaults.elevatedCardColors()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top title + window badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = windowTag,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Center Circular Ring Gauge + Remaining / Used readout
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier.size(96.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 9.dp.toPx()
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                        if (sweepAngle > 0f) {
                            drawArc(
                                color = accent,
                                startAngle = -90f,
                                sweepAngle = sweepAngle,
                                useCenter = false,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = displayValue?.let { "$it%" } ?: "--%",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = accent
                        )
                        Text(
                            text = if (displayValue != null) (if (showUsedPercent) "used" else "left") else "no data",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Bottom progress bar + used % + aligned reset timer
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = usedPercent?.let { "$it% used" } ?: "--% used",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = percent?.let { "$it% free" } ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )
                }

                LinearProgressIndicator(
                    progress = { (displayValue ?: 0) / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = accent,
                    trackColor = trackColor
                )

                Text(
                    text = resetText.ifBlank { "Reset: --" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MiniWindowForecastCard(
    title: String,
    forecast: WindowForecast?,
    resetText: String,
    nowMillis: Long,
    modifier: Modifier = Modifier
) {
    ElevatedCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (forecast == null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Awaiting sync…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                return@Column
            }

            val accent = riskStatusColor(forecast.riskLevel)
            val eta = UsageAnalytics.formatEtaHeadline(forecast, resetText, nowMillis)
            val dailyWarn = UsageAnalytics.formatDailyWarning(forecast)
            val paceMetric = if (forecast.isDailyWindow) {
                "${UsageAnalytics.formatDailyRate(forecast.burnRatePerDay)} · Budget ${UsageAnalytics.formatDailyRate(forecast.dailyBudgetPerDay)}"
            } else {
                "Burn ${UsageAnalytics.formatHourlyRate(forecast.burnRatePerHour)}"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "~${forecast.projectedRemainingClamped.roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }

            Text(
                text = eta,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = if (forecast.riskLevel == RiskLevel.LOW) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    accent
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = dailyWarn ?: paceMetric,
                style = MaterialTheme.typography.labelSmall,
                color = if (dailyWarn != null) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun detectFetchEngineLabel(debugLog: String): String {
    return when {
        debugLog.contains("http-fast", ignoreCase = true) -> "Engine: HTTP Fast-Path (0 WebView)"
        debugLog.contains("section-", ignoreCase = true) ||
            debugLog.contains("bar-", ignoreCase = true) -> "Engine: MutationObserver WebView"
        debugLog.isBlank() -> "Engine: HTTP Fast-Path + Observer Fallback"
        else -> "Engine: Local On-Device Sync"
    }
}

@Composable
private fun StatusBadge(status: SyncStatus, hasCookies: Boolean) {
    val (label, icon, tint) = when (status) {
        SyncStatus.OK -> Triple(
            "Connected",
            Icons.Default.CheckCircle,
            quotaStatusColor(QuotaLevel.HIGH)
        )
        SyncStatus.SIGN_IN_REQUIRED -> Triple(
            "Sign in needed",
            Icons.Default.Warning,
            quotaStatusColor(QuotaLevel.MEDIUM)
        )
        SyncStatus.NETWORK_ERROR, SyncStatus.PARSE_ERROR -> Triple(
            status.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() },
            Icons.Default.ErrorOutline,
            quotaStatusColor(QuotaLevel.LOW)
        )
        SyncStatus.NEVER_SYNCED -> if (hasCookies) {
            Triple("Ready to sync", Icons.Default.CheckCircle, MaterialTheme.colorScheme.primary)
        } else {
            Triple("Not signed in", Icons.Default.AccountCircle, MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    Surface(
        color = tint.copy(alpha = 0.14f),
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = tint
            )
        }
    }
}
