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
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot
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
                    text = "Background Refresh Interval",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "WorkManager refreshes gemini.google.com/usage locally when a network connection is available.",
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
                        Toast.makeText(context, "Background sync enqueued", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Sync, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Run Background Worker Now")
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
