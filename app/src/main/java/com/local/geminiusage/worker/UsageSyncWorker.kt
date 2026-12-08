package com.local.geminiusage.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.local.geminiusage.R
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.scraper.LocalUsageFetcher

class UsageSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private companion object {
        const val SYNC_CHANNEL_ID = "gemini_quota_sync_channel"
        const val SYNC_NOTIFICATION_ID = 4102
    }

    override suspend fun doWork(): Result {
        val repository = UsageRepository(applicationContext)
        val scrapeResult = LocalUsageFetcher.syncAndPersist(applicationContext, repository)

        val intervalMinutes = repository.getSnapshot().syncIntervalMinutes
        if (intervalMinutes in 1..14 && scrapeResult.status != SyncStatus.SIGN_IN_REQUIRED) {
            SyncScheduler.scheduleShortIntervalNext(applicationContext, intervalMinutes)
        }

        return if (scrapeResult.status == SyncStatus.NETWORK_ERROR && runAttemptCount < 2) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(SYNC_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    SYNC_CHANNEL_ID,
                    "Quota Sync",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Brief background refresh of Gemini usage quotas"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }

        val notification = NotificationCompat.Builder(applicationContext, SYNC_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_refresh)
            .setContentTitle("Refreshing Gemini Quota")
            .setContentText("Checking local session & weekly usage…")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .build()

        return ForegroundInfo(SYNC_NOTIFICATION_ID, notification)
    }
}
