package com.local.geminiusage.data

import kotlin.math.max

enum class SyncStatus {
    NEVER_SYNCED,
    OK,
    SIGN_IN_REQUIRED,
    PARSE_ERROR,
    NETWORK_ERROR
}

enum class QuotaLevel {
    HIGH,    // > 50% remaining
    MEDIUM,  // 20..50% remaining
    LOW,     // < 20% remaining
    UNKNOWN
}

enum class RiskLevel {
    LOW,
    MODERATE,
    HIGH,
    DEPLETED
}

enum class DailyWarningLevel {
    OK,
    APPROACHING,
    EXCEEDED,
    DEPLETED
}

enum class WindowKind(val defaultLengthHours: Double) {
    SESSION(5.0),
    WEEKLY(168.0)
}

data class UsageSample(
    val recordedAtMillis: Long,
    val usedPercent: Double,
    val resetsAtMillis: Long?
)

data class HistoryPoint(
    val timeMillis: Long,
    val usedPercent: Double
)

data class WindowForecast(
    val kind: WindowKind,
    val isDailyWindow: Boolean,
    val burnRatePerHour: Double,
    val burnRatePerDay: Double?,
    val safePacePerHour: Double?,
    val dailyBudgetPerDay: Double?,
    val dailyBudgetMode: String?,
    val usedLast24h: Double?,
    val dailyWarningLevel: DailyWarningLevel,
    val expectedUsedNow: Double?,
    val paceDelta: Double?,
    val projectedUsedAtReset: Double,
    val projectedRemainingClamped: Double,
    val projectedRemainingLow: Double,
    val projectedRemainingHigh: Double,
    val depletionProbability: Int,
    val riskLevel: RiskLevel,
    val exhaustsBeforeReset: Boolean,
    val hoursToExhaustion: Double?,
    val estimatedExhaustionAtMillis: Long?,
    val sampleCount: Int,
    val confidence: String,
    val historyPoints: List<HistoryPoint>
)

data class UsageSnapshot(
    val sessionRemainingPercent: Int? = null,
    val sessionResetCountdown: String = "",
    val sessionResetsAtMillis: Long? = null,
    val weeklyRemainingPercent: Int? = null,
    val weeklyResetCountdown: String = "",
    val weeklyResetsAtMillis: Long? = null,
    val lastUpdatedMillis: Long = 0L,
    val status: SyncStatus = SyncStatus.NEVER_SYNCED,
    val syncIntervalMinutes: Int = 30,
    val debugLog: String = "",
    val sessionHistory: List<UsageSample> = emptyList(),
    val weeklyHistory: List<UsageSample> = emptyList()
) {
    val sessionLevel: QuotaLevel
        get() = quotaLevelFor(sessionRemainingPercent)

    val weeklyLevel: QuotaLevel
        get() = quotaLevelFor(weeklyRemainingPercent)

    val hasWeekly: Boolean
        get() = weeklyRemainingPercent != null

    fun formattedLastUpdated(nowMillis: Long = System.currentTimeMillis()): String {
        if (lastUpdatedMillis <= 0L) return "Never"
        val diffMinutes = max(0L, (nowMillis - lastUpdatedMillis) / 60_000L)
        return when {
            diffMinutes < 1L -> "Just now"
            diffMinutes < 60L -> "${diffMinutes}m ago"
            diffMinutes < 1_440L -> "${diffMinutes / 60L}h ago"
            else -> "${diffMinutes / 1_440L}d ago"
        }
    }

    companion object {
        fun quotaLevelFor(remainingPercent: Int?): QuotaLevel = when {
            remainingPercent == null -> QuotaLevel.UNKNOWN
            remainingPercent > 50 -> QuotaLevel.HIGH
            remainingPercent >= 20 -> QuotaLevel.MEDIUM
            else -> QuotaLevel.LOW
        }
    }
}

data class ScrapeResult(
    val status: SyncStatus,
    val sessionRemainingPercent: Int?,
    val sessionResetCountdown: String,
    val weeklyRemainingPercent: Int?,
    val weeklyResetCountdown: String,
    val rawDebugSummary: String
)
