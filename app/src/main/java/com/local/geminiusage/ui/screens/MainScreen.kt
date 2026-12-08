package com.local.geminiusage.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.geminiusage.data.AppThemeConfig
import com.local.geminiusage.data.AppThemeRepository
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.scraper.HttpFastPathScraper
import com.local.geminiusage.scraper.LocalUsageFetcher
import kotlinx.coroutines.delay

@Composable
fun MainScreen(
    themeConfig: AppThemeConfig = AppThemeConfig(),
    themeRepository: AppThemeRepository? = null
) {
    val context = LocalContext.current
    val repository = remember(context) { UsageRepository(context.applicationContext) }
    val resolvedThemeRepo = remember(context, themeRepository) {
        themeRepository ?: AppThemeRepository(context.applicationContext)
    }
    val snapshot by repository.usageFlow.collectAsStateWithLifecycle(initialValue = UsageSnapshot())
    var selectedTab by rememberSaveable { mutableIntStateOf(themeConfig.defaultStartTab) }
    var appliedInitialTab by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(themeConfig.defaultStartTab) {
        if (!appliedInitialTab && themeConfig.defaultStartTab in 0..2) {
            selectedTab = themeConfig.defaultStartTab
            appliedInitialTab = true
        }
    }

    // Foreground live auto-sync loop so short intervals (e.g. 1m / 5m) stay exact while app is open
    LaunchedEffect(snapshot.syncIntervalMinutes) {
        val intervalMs = snapshot.syncIntervalMinutes.coerceIn(1, 1440) * 60_000L
        while (true) {
            delay(intervalMs)
            if (HttpFastPathScraper.hasGoogleSessionCookies()) {
                runCatching { LocalUsageFetcher.syncAndPersist(context, repository) }
            }
        }
    }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    if (isLandscape) {
        Scaffold { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                NavigationRail(modifier = Modifier.safeDrawingPadding()) {
                    NavigationRailItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.Dashboard, contentDescription = "Usage") },
                        label = { Text("Usage") }
                    )
                    NavigationRailItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.Insights, contentDescription = "Forecast") },
                        label = { Text("Forecast") }
                    )
                    NavigationRailItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                        label = { Text("Settings") }
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    when (selectedTab) {
                        0 -> UsageWebViewScreen(
                            snapshot = snapshot,
                            repository = repository,
                            showUsedPercent = themeConfig.showUsedPercent
                        )
                        1 -> ForecastScreen(snapshot = snapshot)
                        2 -> SettingsScreen(
                            snapshot = snapshot,
                            repository = repository,
                            themeConfig = themeConfig,
                            themeRepository = resolvedThemeRepo
                        )
                    }
                }
            }
        }
    } else {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.Dashboard, contentDescription = "Usage") },
                        label = { Text("Usage") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.Insights, contentDescription = "Forecast") },
                        label = { Text("Forecast") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                        label = { Text("Settings") }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    0 -> UsageWebViewScreen(
                        snapshot = snapshot,
                        repository = repository,
                        showUsedPercent = themeConfig.showUsedPercent
                    )
                    1 -> ForecastScreen(snapshot = snapshot)
                    2 -> SettingsScreen(
                        snapshot = snapshot,
                        repository = repository,
                        themeConfig = themeConfig,
                        themeRepository = resolvedThemeRepo
                    )
                }
            }
        }
    }
}
