package com.local.geminiusage.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.webkit.CookieManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.geminiusage.data.AppColorSeed
import com.local.geminiusage.data.AppShapeStyle
import com.local.geminiusage.data.AppThemeConfig
import com.local.geminiusage.data.AppThemeMode
import com.local.geminiusage.data.AppThemeRepository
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    snapshot: UsageSnapshot,
    repository: UsageRepository,
    themeConfig: AppThemeConfig = AppThemeConfig(),
    themeRepository: AppThemeRepository? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val presetIntervals = listOf(1 to "1m", 5 to "5m", 15 to "15m", 30 to "30m", 60 to "1h")
    val widgetConfigRepo = remember(context) { WidgetConfigRepository(context.applicationContext) }
    val resolvedThemeRepo = remember(context, themeRepository) {
        themeRepository ?: AppThemeRepository(context.applicationContext)
    }
    val globalWidgetConfig by widgetConfigRepo.globalConfigFlow.collectAsStateWithLifecycle(
        initialValue = WidgetStyleConfig()
    )

    var showWidgetStudio by remember { mutableStateOf(false) }
    var showCookieImportDialog by remember { mutableStateOf(false) }
    var cookieInput by remember { mutableStateOf("") }
    var isImporting by remember { mutableStateOf(false) }
    var customIntervalText by remember(snapshot.syncIntervalMinutes) { mutableStateOf(snapshot.syncIntervalMinutes.toString()) }

    fun updateAppTheme(transform: (AppThemeConfig) -> AppThemeConfig) {
        scope.launch {
            resolvedThemeRepo.saveThemeConfig(transform(themeConfig))
        }
    }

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

        // Global Material 3 Expressive (M3E) App Appearance & Behavior
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "App Appearance (Material 3 Expressive)",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Globally harmonizes rings, forecast charts, badges, and surfaces across the entire app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "Theme Mode",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeConfig.themeMode == mode,
                            onClick = { updateAppTheme { it.copy(themeMode = mode) } },
                            label = { Text(mode.label) }
                        )
                    }
                }

                Text(
                    text = "M3E Color Scheme",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppColorSeed.entries.forEach { seed ->
                        FilterChip(
                            selected = themeConfig.colorSeed == seed,
                            onClick = { updateAppTheme { it.copy(colorSeed = seed) } },
                            label = { Text(seed.label) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(seed.swatchArgb))
                                )
                            }
                        )
                    }
                }

                Text(
                    text = "Shape Scale",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppShapeStyle.entries.forEach { shape ->
                        FilterChip(
                            selected = themeConfig.shapeStyle == shape,
                            onClick = { updateAppTheme { it.copy(shapeStyle = shape) } },
                            label = { Text(shape.label) }
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("AMOLED Pitch-Black Dark Mode", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Pure black background in dark theme",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = themeConfig.amoledDark,
                        onCheckedChange = { checked -> updateAppTheme { it.copy(amoledDark = checked) } }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Show Used % on Dashboard", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Display consumed % instead of remaining %",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = themeConfig.showUsedPercent,
                        onCheckedChange = { checked -> updateAppTheme { it.copy(showUsedPercent = checked) } }
                    )
                }

                Text(
                    text = "Default Start Tab",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Usage", 1 to "Forecast").forEach { (tabIdx, label) ->
                        FilterChip(
                            selected = themeConfig.defaultStartTab == tabIdx,
                            onClick = { updateAppTheme { it.copy(defaultStartTab = tabIdx) } },
                            label = { Text(label) }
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
                    text = "Home-Screen Widget Appearance",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Customize theme (${globalWidgetConfig.themeStyle.label}), template (${globalWidgetConfig.gaugeVisual.label}), palette (${globalWidgetConfig.accentPalette.label}), opacity, and corner radius across your widgets.",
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
                val activeIntervalLabel = if (snapshot.syncIntervalMinutes == 60) {
                    "1h (60m)"
                } else {
                    "${snapshot.syncIntervalMinutes}m"
                }
                Text(
                    text = "Sync Interval · Active: $activeIntervalLabel",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Choose a preset or enter a custom interval (1–1440 min). Intervals under 15m use chained WorkManager + live foreground refresh (set Battery to Unrestricted for best reliability).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presetIntervals.forEach { (minutes, label) ->
                        FilterChip(
                            selected = snapshot.syncIntervalMinutes == minutes,
                            onClick = {
                                customIntervalText = minutes.toString()
                                scope.launch {
                                    repository.saveSyncInterval(minutes)
                                    SyncScheduler.updatePeriodicInterval(context.applicationContext, minutes)
                                }
                                Toast.makeText(context, "Sync interval set to $label", Toast.LENGTH_SHORT).show()
                            },
                            label = { Text(label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customIntervalText,
                        onValueChange = { input ->
                            customIntervalText = input.filter { it.isDigit() }.take(4)
                        },
                        label = { Text("Custom (minutes)") },
                        placeholder = { Text("1 – 1440") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val parsed = customIntervalText.toIntOrNull()
                            if (parsed == null || parsed !in 1..1440) {
                                Toast.makeText(
                                    context,
                                    "Enter a number between 1 and 1440 minutes",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@Button
                            }
                            scope.launch {
                                repository.saveSyncInterval(parsed)
                                SyncScheduler.updatePeriodicInterval(context.applicationContext, parsed)
                            }
                            Toast.makeText(context, "Sync interval set to ${parsed}m", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text("Apply")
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
