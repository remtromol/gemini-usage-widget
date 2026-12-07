package com.local.geminiusage.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.widgetConfigStore by preferencesDataStore(name = "gemini_widget_configs")

enum class QuotaDisplayMode(val label: String) {
    REMAINING("Remaining % (e.g. 72% left)"),
    USED("Used % (e.g. 28% used)")
}

enum class WidgetThemeStyle(val label: String) {
    DYNAMIC("System / Material You"),
    OLED_DARK("OLED Pitch Black"),
    TRANSLUCENT("Glass / Translucent"),
    HIGH_CONTRAST("High Contrast Dark")
}

enum class WidgetAccentPalette(val label: String) {
    TRAFFIC_LIGHT("Traffic Light (Green / Amber / Red)"),
    GEMINI_BLUE("Gemini Blue & Violet"),
    EMERALD_TEAL("Emerald & Teal"),
    MONOCHROME("Minimal Monochrome")
}

enum class WidgetWindowFilter(val label: String) {
    BOTH_HORIZONTAL("Session + Weekly (Side-by-Side)"),
    BOTH_STACKED("Session + Weekly (Stacked)"),
    SESSION_ONLY("Session Only (5h Window)"),
    WEEKLY_ONLY("Weekly Only (7d Window)")
}

enum class WidgetGaugeVisual(val label: String) {
    PROGRESS_BARS("Clean Progress Bars"),
    CIRCULAR_RINGS("Circular Ring Gauges"),
    SPARKLINE_CARD("Quota + Burn Sparkline"),
    DAILY_BURN_BARS("7-Day Daily Burn Bars"),
    PACE_SPEEDOMETER("Pace-ometer Speedometer")
}

enum class WidgetTapAction(val label: String) {
    OPEN_APP("Open Gemini Usage App"),
    REFRESH_ONLY("Refresh Quotas Immediately")
}

/**
 * Per-widget (keyed by Android appWidgetId) or global default visual configuration.
 */
data class WidgetStyleConfig(
    val displayMode: QuotaDisplayMode = QuotaDisplayMode.REMAINING,
    val themeStyle: WidgetThemeStyle = WidgetThemeStyle.DYNAMIC,
    val accentPalette: WidgetAccentPalette = WidgetAccentPalette.TRAFFIC_LIGHT,
    val windowFilter: WidgetWindowFilter = WidgetWindowFilter.BOTH_HORIZONTAL,
    val gaugeVisual: WidgetGaugeVisual = WidgetGaugeVisual.PROGRESS_BARS,
    val showResetTimers: Boolean = true,
    val showForecastFooter: Boolean = true,
    val showHeaderTimestamp: Boolean = true,
    val backgroundAlphaPercent: Int = 100,
    val cornerRadiusDp: Int = 22,
    val tapAction: WidgetTapAction = WidgetTapAction.OPEN_APP
) {
    fun formatPercentValue(remainingPercent: Int?, includeWord: Boolean): String {
        if (remainingPercent == null) return "--%"
        val clampedRem = remainingPercent.coerceIn(0, 100)
        return when (displayMode) {
            QuotaDisplayMode.REMAINING -> if (includeWord) "$clampedRem% left" else "$clampedRem%"
            QuotaDisplayMode.USED -> {
                val used = (100 - clampedRem).coerceIn(0, 100)
                if (includeWord) "$used% used" else "$used%"
            }
        }
    }

    fun progressFraction(remainingPercent: Int?): Float {
        if (remainingPercent == null) return 0f
        val clampedRem = remainingPercent.coerceIn(0, 100)
        return when (displayMode) {
            QuotaDisplayMode.REMAINING -> clampedRem / 100f
            QuotaDisplayMode.USED -> (100 - clampedRem) / 100f
        }
    }

    fun toJson(): String {
        return JSONObject().apply {
            put("displayMode", displayMode.name)
            put("themeStyle", themeStyle.name)
            put("accentPalette", accentPalette.name)
            put("windowFilter", windowFilter.name)
            put("gaugeVisual", gaugeVisual.name)
            put("showResetTimers", showResetTimers)
            put("showForecastFooter", showForecastFooter)
            put("showHeaderTimestamp", showHeaderTimestamp)
            put("backgroundAlphaPercent", backgroundAlphaPercent.coerceIn(15, 100))
            put("cornerRadiusDp", cornerRadiusDp.coerceIn(8, 32))
            put("tapAction", tapAction.name)
        }.toString()
    }

    companion object {
        fun fromJson(raw: String?): WidgetStyleConfig? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                WidgetStyleConfig(
                    displayMode = runCatching {
                        QuotaDisplayMode.valueOf(obj.optString("displayMode"))
                    }.getOrDefault(QuotaDisplayMode.REMAINING),
                    themeStyle = runCatching {
                        WidgetThemeStyle.valueOf(obj.optString("themeStyle"))
                    }.getOrDefault(WidgetThemeStyle.DYNAMIC),
                    accentPalette = runCatching {
                        WidgetAccentPalette.valueOf(obj.optString("accentPalette"))
                    }.getOrDefault(WidgetAccentPalette.TRAFFIC_LIGHT),
                    windowFilter = runCatching {
                        WidgetWindowFilter.valueOf(obj.optString("windowFilter"))
                    }.getOrDefault(WidgetWindowFilter.BOTH_HORIZONTAL),
                    gaugeVisual = runCatching {
                        WidgetGaugeVisual.valueOf(obj.optString("gaugeVisual"))
                    }.getOrDefault(WidgetGaugeVisual.PROGRESS_BARS),
                    showResetTimers = obj.optBoolean("showResetTimers", true),
                    showForecastFooter = obj.optBoolean("showForecastFooter", true),
                    showHeaderTimestamp = obj.optBoolean("showHeaderTimestamp", true),
                    backgroundAlphaPercent = obj.optInt("backgroundAlphaPercent", 100).coerceIn(15, 100),
                    cornerRadiusDp = obj.optInt("cornerRadiusDp", 22).coerceIn(8, 32),
                    tapAction = runCatching {
                        WidgetTapAction.valueOf(obj.optString("tapAction"))
                    }.getOrDefault(WidgetTapAction.OPEN_APP)
                )
            }.getOrNull()
        }
    }
}

class WidgetConfigRepository(private val context: Context) {

    private val globalKey = stringPreferencesKey("global_widget_style_json")
    private fun instanceKey(appWidgetId: Int) = stringPreferencesKey("widget_instance_$appWidgetId")

    val globalConfigFlow: Flow<WidgetStyleConfig> = context.widgetConfigStore.data.map { prefs ->
        WidgetStyleConfig.fromJson(prefs[globalKey]) ?: WidgetStyleConfig()
    }

    suspend fun getGlobalConfig(): WidgetStyleConfig = globalConfigFlow.first()

    suspend fun saveGlobalConfig(config: WidgetStyleConfig) {
        context.widgetConfigStore.edit { prefs ->
            prefs[globalKey] = config.toJson()
        }
    }

    suspend fun getConfigForWidget(appWidgetId: Int): WidgetStyleConfig {
        val prefs: Preferences = context.widgetConfigStore.data.first()
        val specific = WidgetStyleConfig.fromJson(prefs[instanceKey(appWidgetId)])
        if (specific != null) return specific
        return WidgetStyleConfig.fromJson(prefs[globalKey]) ?: WidgetStyleConfig()
    }

    suspend fun hasSpecificConfig(appWidgetId: Int): Boolean {
        val prefs = context.widgetConfigStore.data.first()
        return prefs.contains(instanceKey(appWidgetId))
    }

    suspend fun saveConfigForWidget(appWidgetId: Int, config: WidgetStyleConfig) {
        context.widgetConfigStore.edit { prefs ->
            prefs[instanceKey(appWidgetId)] = config.toJson()
        }
    }

    suspend fun deleteConfigForWidget(appWidgetId: Int) {
        context.widgetConfigStore.edit { prefs ->
            prefs.remove(instanceKey(appWidgetId))
        }
    }
}
