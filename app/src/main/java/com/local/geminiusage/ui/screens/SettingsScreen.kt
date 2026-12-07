package com.local.geminiusage.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.webkit.CookieManager
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.data.WidgetConfigRepository
import com.local.geminiusage.data.WidgetStyleConfig
import com.local.geminiusage.scraper.LocalUsageFetcher
import com.local.geminiusage.scraper.SessionCookieImporter
import com.local.geminiusage.widget.WidgetUpdater
import com.local.geminiusage.worker.SyncScheduler
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    snapshot: UsageSnapshot,
    repository: UsageRepository
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val intervals = listOf(15, 30, 60)
    val widgetConfigRepo = remember(context) { WidgetConfigRepository(context.applicationContext) }
    val globalWidgetConfig by widgetConfigRepo.globalConfigFlow.collectAsStateWithLifecycle(
        initialValue = WidgetStyleConfig()
    )

    var showWidgetStudio by remember { mutableStateOf(false) }
    var showCookieImportDialog by remember { mutableStateOf(false) }
    var cookieInput by remember { mutableStateOf("") }
    var isImporting by remember { mutableStateOf(false) }

    if (showWidgetStudio) {
        Dialog(
            onDismissRequest = { showWidgetStudio = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            WidgetStudioScreen(
                title = "Widget Theme & Defaults",
                subtitle = "Applies to all standard widgets (Custom Studio widgets can override per instance)",
                initialConfig = globalWidgetConfig,
                snapshot = snapshot,
                confirmLabel = "Save",
                onSave = { updated ->
                    scope.launch {
                        widgetConfigRepo.saveGlobalConfig(updated)
                        WidgetUpdater.updateAllWidgets(context.applicationContext)
                        showWidgetStudio = false
                        Toast.makeText(context, "Updated home-screen widgets", Toast.LENGTH_SHORT).show()
                    }
                },
                onCancel = { showWidgetStudio = false }
            )
        }
    }

    if (showCookieImportDialog) {
        AlertDialog(
            onDismissRequest = { if (!isImporting) showCookieImportDialog = false },
            title = { Text("Import Google Session Cookies") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste a Cookie header (e.g. __Secure-1PSID=...; SID=...), Cookie-Editor JSON, or Netscape cookies.txt lines for gemini.google.com. Stored 100% locally in Android's CookieManager.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = cookieInput,
                        onValueChange = { cookieInput = it },
                        placeholder = { Text("__Secure-1PSID=...; __Secure-1PSIDTS=...") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isImporting && cookieInput.isNotBlank(),
                    onClick = {
                        val count = SessionCookieImporter.importCookies(cookieInput)
                        if (count <= 0) {
                            Toast.makeText(
                                context,
                                "No valid cookie pairs recognized",
                                Toast.LENGTH_SHORT
                            ).show()
                            return@Button
                        }
                        isImporting = true
                        scope.launch {
                            try {
                                val res = LocalUsageFetcher.syncAndPersist(context, repository)
                                cookieInput = ""
                                showCookieImportDialog = false
                                val msg = if (res.status == SyncStatus.OK) {
                                    "Imported $count cookies & synced quotas!"
                                } else {
                                    "Imported $count cookies (sync status: ${res.status})"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            } finally {
                                isImporting = false
                            }
                        }
                    }
                ) {
                    Text(if (isImporting) "Verifying…" else "Import & Sync")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isImporting,
                    onClick = { showCookieImportDialog = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineSmall
        )

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Home-Screen Widget Appearance",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Customize theme (${globalWidgetConfig.themeStyle.label}), metric (${globalWidgetConfig.displayMode.name.lowercase()} %), palette, opacity, and corner radius across your widgets.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = { showWidgetStudio = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Palette, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Widget Customizer")
                }
            }
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Background Refresh Interval",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "WorkManager checks gemini.google.com/usage locally using a lightweight HTTP fast-path first, falling back to an event-driven WebView only when JS hydration is needed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    intervals.forEach { minutes ->
                        FilterChip(
                            selected = snapshot.syncIntervalMinutes == minutes,
                            onClick = {
                                scope.launch {
                                    repository.saveSyncInterval(minutes)
                                    SyncScheduler.updatePeriodicInterval(context.applicationContext, minutes)
                                }
                            },
                            label = { Text("${minutes}m") }
                        )
                    }
                }
            }
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Battery Optimization",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Set this app to Unrestricted so Android does not defer periodic widget updates.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        val batteryIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        val fallbackIntent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                        runCatching { context.startActivity(batteryIntent) }
                            .onFailure { context.startActivity(fallbackIntent) }
                    }
                ) {
                    Icon(Icons.Default.BatteryChargingFull, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Battery Settings")
                }
            }
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Sync & Session",
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedButton(
                    onClick = {
                        SyncScheduler.triggerImmediateSync(context.applicationContext)
                        Toast.makeText(context, "Expedited sync enqueued", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Sync, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Run Expedited Worker Now")
                }

                OutlinedButton(
                    onClick = { showCookieImportDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Key, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Import Session Cookies (No Login Flow)")
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            repository.clearForecastHistory()
                            WidgetUpdater.updateAllWidgets(context.applicationContext)
                        }
                        Toast.makeText(context, "Forecast history cleared", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CleaningServices, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Clear Forecast History")
                }

                OutlinedButton(
                    onClick = {
                        CookieManager.getInstance().removeAllCookies {
                            CookieManager.getInstance().flush()
                        }
                        scope.launch {
                            repository.clearUsageData()
                            WidgetUpdater.updateAllWidgets(context.applicationContext)
                        }
                        Toast.makeText(context, "WebView cookies & history cleared", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sign Out & Clear Cookies")
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "100% local on-device execution · Zero external servers · Permissions: INTERNET, ACCESS_NETWORK_STATE.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
