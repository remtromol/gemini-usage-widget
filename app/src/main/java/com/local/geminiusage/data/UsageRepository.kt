package com.local.geminiusage.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.usageDataStore by preferencesDataStore(name = "gemini_usage_prefs")

class UsageRepository(private val context: Context) {

    private companion object {
        const val MAX_HISTORY_SAMPLES = 120
        const val HISTORY_SCHEMA_VERSION = 2
    }

    private object Keys {
        val SESSION_REMAINING = intPreferencesKey("remaining_percent")
        val SESSION_RESET_TEXT = stringPreferencesKey("reset_countdown")
        val SESSION_RESETS_AT = longPreferencesKey("session_resets_at")

        val WEEKLY_REMAINING = intPreferencesKey("weekly_remaining_percent")
        val WEEKLY_RESET_TEXT = stringPreferencesKey("weekly_reset_countdown")
        val WEEKLY_RESETS_AT = longPreferencesKey("weekly_resets_at")

        val LAST_UPDATED_MILLIS = longPreferencesKey("last_updated_millis")
        val SYNC_STATUS = stringPreferencesKey("sync_status")
        val SYNC_INTERVAL_MINUTES = intPreferencesKey("sync_interval_minutes")
        val DEBUG_LOG = stringPreferencesKey("debug_log")

        val SESSION_HISTORY_JSON = stringPreferencesKey("session_history_json")
        val WEEKLY_HISTORY_JSON = stringPreferencesKey("weekly_history_json")
        val HISTORY_SCHEMA = intPreferencesKey("history_schema_version")
    }

    val usageFlow: Flow<UsageSnapshot> = context.usageDataStore.data.map(::mapPrefs)

    suspend fun getSnapshot(): UsageSnapshot = usageFlow.first()

    /**
     * Clears pre-v1.2 flipped history samples once while keeping login cookies and settings intact.
     */
    suspend fun migrateHistoryIfNeeded() {
        context.usageDataStore.edit { prefs ->
            val current = prefs[Keys.HISTORY_SCHEMA] ?: 1
            if (current < HISTORY_SCHEMA_VERSION) {
                prefs.remove(Keys.SESSION_HISTORY_JSON)
                prefs.remove(Keys.WEEKLY_HISTORY_JSON)
                prefs[Keys.HISTORY_SCHEMA] = HISTORY_SCHEMA_VERSION
            }
        }
    }

    suspend fun saveScrapeResult(result: ScrapeResult) {
        val now = System.currentTimeMillis()
        context.usageDataStore.edit { prefs ->
            prefs[Keys.HISTORY_SCHEMA] = HISTORY_SCHEMA_VERSION
            prefs[Keys.SYNC_STATUS] = result.status.name
            prefs[Keys.DEBUG_LOG] = result.rawDebugSummary

            if (result.status == SyncStatus.OK) {
                prefs[Keys.LAST_UPDATED_MILLIS] = now

                if (result.sessionRemainingPercent != null) {
                    val rem = result.sessionRemainingPercent.coerceIn(0, 100)
                    val resetsAt = ResetTimeParser.parseToEpochMillis(result.sessionResetCountdown, now)
                    prefs[Keys.SESSION_REMAINING] = rem
                    prefs[Keys.SESSION_RESET_TEXT] = result.sessionResetCountdown
                    if (resetsAt != null) prefs[Keys.SESSION_RESETS_AT] = resetsAt else prefs.remove(Keys.SESSION_RESETS_AT)

                    val updatedHistory = appendSample(
                        decodeSamples(prefs[Keys.SESSION_HISTORY_JSON]),
                        UsageSample(now, (100 - rem).toDouble(), resetsAt)
                    )
                    prefs[Keys.SESSION_HISTORY_JSON] = encodeSamples(updatedHistory)
                }

                if (result.weeklyRemainingPercent != null) {
                    val rem = result.weeklyRemainingPercent.coerceIn(0, 100)
                    val resetsAt = ResetTimeParser.parseToEpochMillis(result.weeklyResetCountdown, now)
                    prefs[Keys.WEEKLY_REMAINING] = rem
                    prefs[Keys.WEEKLY_RESET_TEXT] = result.weeklyResetCountdown
                    if (resetsAt != null) prefs[Keys.WEEKLY_RESETS_AT] = resetsAt else prefs.remove(Keys.WEEKLY_RESETS_AT)

                    val updatedHistory = appendSample(
                        decodeSamples(prefs[Keys.WEEKLY_HISTORY_JSON]),
                        UsageSample(now, (100 - rem).toDouble(), resetsAt)
                    )
                    prefs[Keys.WEEKLY_HISTORY_JSON] = encodeSamples(updatedHistory)
                }
            } else if (result.status == SyncStatus.SIGN_IN_REQUIRED) {
                prefs[Keys.LAST_UPDATED_MILLIS] = now
            }
        }
    }

    suspend fun saveSyncInterval(minutes: Int) {
        val clamped = when (minutes) {
            15, 30, 60 -> minutes
            else -> 30
        }
        context.usageDataStore.edit { prefs ->
            prefs[Keys.SYNC_INTERVAL_MINUTES] = clamped
        }
    }

    suspend fun clearForecastHistory() {
        context.usageDataStore.edit { prefs ->
            prefs.remove(Keys.SESSION_HISTORY_JSON)
            prefs.remove(Keys.WEEKLY_HISTORY_JSON)
            prefs[Keys.HISTORY_SCHEMA] = HISTORY_SCHEMA_VERSION
        }
    }

    suspend fun clearUsageData() {
        context.usageDataStore.edit { prefs ->
            prefs.remove(Keys.SESSION_REMAINING)
            prefs.remove(Keys.SESSION_RESET_TEXT)
            prefs.remove(Keys.SESSION_RESETS_AT)
            prefs.remove(Keys.WEEKLY_REMAINING)
            prefs.remove(Keys.WEEKLY_RESET_TEXT)
            prefs.remove(Keys.WEEKLY_RESETS_AT)
            prefs.remove(Keys.LAST_UPDATED_MILLIS)
            prefs.remove(Keys.SESSION_HISTORY_JSON)
            prefs.remove(Keys.WEEKLY_HISTORY_JSON)
            prefs[Keys.SYNC_STATUS] = SyncStatus.SIGN_IN_REQUIRED.name
            prefs[Keys.DEBUG_LOG] = "Session cleared by user."
        }
    }

    private fun mapPrefs(prefs: Preferences): UsageSnapshot {
        val statusName = prefs[Keys.SYNC_STATUS] ?: SyncStatus.NEVER_SYNCED.name
        val status = runCatching { SyncStatus.valueOf(statusName) }
            .getOrDefault(SyncStatus.NEVER_SYNCED)
        return UsageSnapshot(
            sessionRemainingPercent = prefs[Keys.SESSION_REMAINING],
            sessionResetCountdown = prefs[Keys.SESSION_RESET_TEXT].orEmpty(),
            sessionResetsAtMillis = prefs[Keys.SESSION_RESETS_AT],
            weeklyRemainingPercent = prefs[Keys.WEEKLY_REMAINING],
            weeklyResetCountdown = prefs[Keys.WEEKLY_RESET_TEXT].orEmpty(),
            weeklyResetsAtMillis = prefs[Keys.WEEKLY_RESETS_AT],
            lastUpdatedMillis = prefs[Keys.LAST_UPDATED_MILLIS] ?: 0L,
            status = status,
            syncIntervalMinutes = prefs[Keys.SYNC_INTERVAL_MINUTES] ?: 30,
            debugLog = prefs[Keys.DEBUG_LOG].orEmpty(),
            sessionHistory = decodeSamples(prefs[Keys.SESSION_HISTORY_JSON]),
            weeklyHistory = decodeSamples(prefs[Keys.WEEKLY_HISTORY_JSON])
        )
    }

    private fun appendSample(existing: List<UsageSample>, sample: UsageSample): List<UsageSample> {
        val mutable = existing.toMutableList()
        val last = mutable.lastOrNull()
        if (last != null &&
            (sample.recordedAtMillis - last.recordedAtMillis) < 60_000L &&
            last.usedPercent == sample.usedPercent
        ) {
            mutable[mutable.lastIndex] = sample
        } else {
            mutable.add(sample)
        }
        return if (mutable.size > MAX_HISTORY_SAMPLES) {
            mutable.takeLast(MAX_HISTORY_SAMPLES)
        } else {
            mutable
        }
    }

    private fun encodeSamples(samples: List<UsageSample>): String {
        val arr = JSONArray()
        for (s in samples) {
            val obj = JSONObject()
            obj.put("t", s.recordedAtMillis)
            obj.put("u", s.usedPercent)
            if (s.resetsAtMillis != null) obj.put("r", s.resetsAtMillis)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodeSamples(raw: String?): List<UsageSample> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val t = obj.optLong("t", -1L)
                    val u = obj.optDouble("u", Double.NaN)
                    if (t > 0L && !u.isNaN()) {
                        val r = if (obj.has("r") && !obj.isNull("r")) obj.optLong("r") else null
                        add(UsageSample(t, u, r))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}
