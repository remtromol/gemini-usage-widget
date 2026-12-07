package com.local.geminiusage.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.local.geminiusage.data.ScrapeResult
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.scraper.OffscreenWebViewScraper
import com.local.geminiusage.widget.WidgetUpdater
import kotlinx.coroutines.withTimeoutOrNull

class UsageSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repository = UsageRepository(applicationContext)
        repository.migrateHistoryIfNeeded()
        val scraper = OffscreenWebViewScraper(applicationContext)

        val scrapeResult = withTimeoutOrNull(35_000L) {
            scraper.scrape()
        } ?: ScrapeResult(
            status = SyncStatus.NETWORK_ERROR,
            sessionRemainingPercent = null,
            sessionResetCountdown = "",
            weeklyRemainingPercent = null,
            weeklyResetCountdown = "",
            rawDebugSummary = "Background sync timed out after 35s."
        )

        repository.saveScrapeResult(scrapeResult)
        WidgetUpdater.updateAllWidgets(applicationContext)

        return if (scrapeResult.status == SyncStatus.NETWORK_ERROR && runAttemptCount < 2) {
            Result.retry()
        } else {
            Result.success()
        }
    }
}
