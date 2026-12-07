package com.local.geminiusage

import android.app.Application
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.worker.SyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GeminiUsageApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            val repo = UsageRepository(applicationContext)
            repo.migrateHistoryIfNeeded()
            val interval = repo.getSnapshot().syncIntervalMinutes
            SyncScheduler.ensurePeriodicScheduled(applicationContext, interval)
        }
    }
}
