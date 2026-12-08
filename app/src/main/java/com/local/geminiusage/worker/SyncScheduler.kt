package com.local.geminiusage.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object SyncScheduler {

    private const val PERIODIC_WORK_NAME = "gemini_usage_periodic_sync"
    private const val SHORT_CHAIN_WORK_NAME = "gemini_usage_short_chain_sync"
    private const val IMMEDIATE_WORK_NAME = "gemini_usage_immediate_sync"

    private const val MIN_PERIODIC_MINUTES = 15

    private val networkConstraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun ensurePeriodicScheduled(context: Context, intervalMinutes: Int) {
        val clamped = intervalMinutes.coerceIn(1, 1440)
        val wm = WorkManager.getInstance(context)

        if (clamped >= MIN_PERIODIC_MINUTES) {
            wm.cancelUniqueWork(SHORT_CHAIN_WORK_NAME)
            val request = PeriodicWorkRequestBuilder<UsageSyncWorker>(clamped.toLong(), TimeUnit.MINUTES)
                .setConstraints(networkConstraints)
                .build()

            wm.enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        } else {
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            val request = OneTimeWorkRequestBuilder<UsageSyncWorker>()
                .setInitialDelay(clamped.toLong(), TimeUnit.MINUTES)
                .setConstraints(networkConstraints)
                .build()

            wm.enqueueUniqueWork(
                SHORT_CHAIN_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }

    fun updatePeriodicInterval(context: Context, intervalMinutes: Int) {
        val clamped = intervalMinutes.coerceIn(1, 1440)
        val wm = WorkManager.getInstance(context)

        if (clamped >= MIN_PERIODIC_MINUTES) {
            wm.cancelUniqueWork(SHORT_CHAIN_WORK_NAME)
            val request = PeriodicWorkRequestBuilder<UsageSyncWorker>(clamped.toLong(), TimeUnit.MINUTES)
                .setConstraints(networkConstraints)
                .build()

            wm.enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        } else {
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            scheduleShortIntervalNext(context, clamped)
        }
    }

    /**
     * WorkManager PeriodicWorkRequest enforces a 15-minute minimum, so sub-15m intervals (e.g. 1m, 5m)
     * are chained via OneTimeWorkRequest with an exact initialDelay and re-enqueued after each run.
     */
    fun scheduleShortIntervalNext(context: Context, intervalMinutes: Int) {
        val clamped = intervalMinutes.coerceIn(1, MIN_PERIODIC_MINUTES - 1)
        val request = OneTimeWorkRequestBuilder<UsageSyncWorker>()
            .setInitialDelay(clamped.toLong(), TimeUnit.MINUTES)
            .setConstraints(networkConstraints)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            SHORT_CHAIN_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun triggerImmediateSync(context: Context) {
        val request = OneTimeWorkRequestBuilder<UsageSyncWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
