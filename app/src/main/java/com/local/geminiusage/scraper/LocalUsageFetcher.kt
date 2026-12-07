package com.local.geminiusage.scraper

import android.content.Context
import com.local.geminiusage.data.ScrapeResult
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.widget.WidgetUpdater
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Unified local quota fetcher used by both manual in-app refresh and background WorkManager jobs.
 *
 * Strategy:
 * 1. Try [HttpFastPathScraper] on Dispatchers.IO first (<1s, zero WebView RAM/CPU).
 *    - Immediately returns if quotas are parsed from SSR/Wiz data OR if cookies are missing/expired.
 * 2. If the HTTP fast-path hits a client-rendered shell requiring JS execution, seamlessly fall back
 *    to [OffscreenWebViewScraper] with its event-driven MutationObserver bridge.
 * 3. Serializes concurrent sync attempts with a process-wide [Mutex] so tapping Refresh in the app
 *    and on a home-screen widget never spawns two WebViews simultaneously.
 */
object LocalUsageFetcher {

    private val syncMutex = Mutex()

    suspend fun fetchOnly(context: Context): ScrapeResult = syncMutex.withLock {
        val appContext = context.applicationContext

        // 1. Lightweight HTTP fast-path
        val fastResult = HttpFastPathScraper.tryScrape()
        if (fastResult != null &&
            (fastResult.status == SyncStatus.OK || fastResult.status == SyncStatus.SIGN_IN_REQUIRED)
        ) {
            return@withLock fastResult
        }

        // 2. Event-driven MutationObserver WebView fallback
        val webViewScraper = OffscreenWebViewScraper(appContext)
        withTimeoutOrNull(30_000L) {
            webViewScraper.scrape()
        } ?: ScrapeResult(
            status = SyncStatus.NETWORK_ERROR,
            sessionRemainingPercent = null,
            sessionResetCountdown = "",
            weeklyRemainingPercent = null,
            weeklyResetCountdown = "",
            rawDebugSummary = "Local sync timed out after 30s."
        )
    }

    suspend fun syncAndPersist(
        context: Context,
        repository: UsageRepository = UsageRepository(context.applicationContext)
    ): ScrapeResult {
        val appContext = context.applicationContext
        repository.migrateHistoryIfNeeded()
        val result = fetchOnly(appContext)
        repository.saveScrapeResult(result)
        WidgetUpdater.updateAllWidgets(appContext)
        return result
    }
}
