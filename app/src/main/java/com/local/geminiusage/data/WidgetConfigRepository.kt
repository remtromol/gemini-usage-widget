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
import kotlin.math.roundToInt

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
    MATERIAL_EXPRESSIVE("M3E Expressive"),
    TRAFFIC_LIGHT("Traffic Light"),
    GEMINI_BLUE("Gemini Blue & Violet"),
    EMERALD_TEAL("Emerald & Teal"),
    MONOCHROME("Minimal Monochrome"),
    WARM_AMBER("Warm Amber"),
    SUNSET_CORAL("Sunset Coral"),
    NORD_FROST("Nord Frost"),
    TERMINAL_GREEN("Terminal Green")
}

enum class WidgetWindowFilter(val label: String) {
    BOTH_HORIZONTAL("Session + Weekly (Side-by-Side)"),
    BOTH_STACKED("Session + Weekly (Stacked)"),
    SESSION_ONLY("Session Only (5h)"),
    WEEKLY_ONLY("Weekly Only (7d)")
}

enum class WidgetGaugeVisual(val label: String) {
    PROGRESS_BARS("Progress Bars"),
    CIRCULAR_RINGS("Circular Rings"),
    SPARKLINE_CARD("Burn Sparkline"),
    DAILY_BURN_BARS("7-Day Bars"),
    PACE_SPEEDOMETER("Pace-ometer"),
    SEGMENTED_BATTERY("Segmented LED"),
    HERO_COUNTDOWN("Hero Countdown"),
    RING_FORECAST_SPLIT("Ring + Forecast"),
    WEEKLY_HEAT_STRIP("7-Day Heat Strip"),
    MINIMAL_TEXT_STRIP("Wallpaper Strip")
}

enum class WidgetTapAction(val label: String) {
    OPEN_APP("Open Gemini Usage App"),
    REFRESH_ONLY("Refresh Quotas Immediately")
}

enum class WidgetFontScale(val label: String, val multiplier: Float) {
    COMPACT("Compact", 0.88f),
    STANDARD("Standard", 1.0f),
    LARGE("Large", 1.15f)
}

enum class WidgetDensity(val label: String, val padDeltaDp: Int) {
    TIGHT("Tight", -3),
    BALANCED("Balanced", 0),
    COZY("Cozy", 4)
}

enum class WidgetBorderStyle(val label: String) {
    NONE("None"),
    SUBTLE("Subtle Hairline"),
    ACCENT("Accent Outline")
}

data class WidgetStylePreset(
    val name: String,
    val config: WidgetStyleConfig
)

object WidgetStylePresets {
    val ALL: List<WidgetStylePreset> = listOf(
        WidgetStylePreset(
            name = "Material You",
            config = WidgetStyleConfig(
                themeStyle = WidgetThemeStyle.DYNAMIC,
                accentPalette = WidgetAccentPalette.MATERIAL_EXPRESSIVE,
                gaugeVisual = WidgetGaugeVisual.PROGRESS_BARS,
                borderStyle = WidgetBorderStyle.NONE
            )
        ),
        WidgetStylePreset(
            name = "Minimal OLED",
            config = WidgetStyleConfig(
                themeStyle = WidgetThemeStyle.OLED_DARK,
                accentPalette = WidgetAccentPalette.GEMINI_BLUE,
                gaugeVisual = WidgetGaugeVisual.CIRCULAR_RINGS,
                borderStyle = WidgetBorderStyle.SUBTLE,
                showHeaderTimestamp = false
            )
        ),
        WidgetStylePreset(
            name = "Frosted Glass",
            config = WidgetStyleConfig(
                themeStyle = WidgetThemeStyle.TRANSLUCENT,
                accentPalette = WidgetAccentPalette.NORD_FROST,
                gaugeVisual = WidgetGaugeVisual.RING_FORECAST_SPLIT,
                backgroundAlphaPercent = 72,
                borderStyle = WidgetBorderStyle.SUBTLE
            )
        ),
        WidgetStylePreset(
            name = "Warm Amber",
            config = WidgetStyleConfig(
                themeStyle = WidgetThemeStyle.OLED_DARK,
                accentPalette = WidgetAccentPalette.WARM_AMBER,
                gaugeVisual = WidgetGaugeVisual.SEGMENTED_BATTERY,
                borderStyle = WidgetBorderStyle.ACCENT
            )
        ),
        WidgetStylePreset(
            name = "Desk Hero",
            config = WidgetStyleConfig(
                themeStyle = WidgetThemeStyle.HIGH_CONTRAST,
                accentPalette = WidgetAccentPalette.EMERALD_TEAL,
                gaugeVisual = WidgetGaugeVisual.HERO_COUNTDOWN,
                fontScale = WidgetFontScale.LARGE,
                borderStyle = WidgetBorderStyle.SUBTLE
            )
        ),
        WidgetStylePreset(
            name = "Wallpaper Strip",
            config = WidgetStyleConfig(
                themeStyle = WidgetThemeStyle.TRANSLUCENT,
                accentPalette = WidgetAccentPalette.MONOCHROME,
                gaugeVisual = WidgetGaugeVisual.MINIMAL_TEXT_STRIP,
                showHeader = false,
                showForecastFooter = false,
                borderStyle = WidgetBorderStyle.NONE
            )
        )
    )
}

/**
 * Per-widget (keyed by Android appWidgetId) or global default visual configuration.
 */
data class WidgetStyleConfig(
    val displayMode: QuotaDisplayMode = QuotaDisplayMode.REMAINING,
    val themeStyle: WidgetThemeStyle = WidgetThemeStyle.DYNAMIC,
    val accentPalette: WidgetAccentPalette = WidgetAccentPalette.MATERIAL_EXPRESSIVE,
    val windowFilter: WidgetWindowFilter = WidgetWindowFilter.BOTH_HORIZONTAL,
    val gaugeVisual: WidgetGaugeVisual = WidgetGaugeVisual.PROGRESS_BARS,
    val showResetTimers: Boolean = true,
    val showForecastFooter: Boolean = true,
    val showHeaderTimestamp: Boolean = true,
    val backgroundAlphaPercent: Int = 100,
    val cornerRadiusDp: Int = 22,
    val tapAction: WidgetTapAction = WidgetTapAction.OPEN_APP,
    val showHeader: Boolean = true,
    val customTitle: String = "",
    val showRefreshButton: Boolean = true,
    val fontScale: WidgetFontScale = WidgetFontScale.STANDARD,
    val density: WidgetDensity = WidgetDensity.BALANCED,
    val borderStyle: WidgetBorderStyle = WidgetBorderStyle.NONE
) {
    fun scaledSp(baseSp: Int): Int = (baseSp * fontScale.multiplier).roundToInt().coerceAtLeast(8)

    fun resolvedTitle(defaultTitle: String): String = customTitle.trim().ifBlank { defaultTitle }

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
            put("showHeader", showHeader)
            put("customTitle", customTitle.take(28))
            put("showRefreshButton", showRefreshButton)
            put("fontScale", fontScale.name)
            put("density", density.name)
            put("borderStyle", borderStyle.name)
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
                    }.getOrDefault(WidgetAccentPalette.MATERIAL_EXPRESSIVE),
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
                    }.getOrDefault(WidgetTapAction.OPEN_APP),
                    showHeader = obj.optBoolean("showHeader", true),
                    customTitle = obj.optString("customTitle", "").take(28),
                    showRefreshButton = obj.optBoolean("showRefreshButton", true),
                    fontScale = runCatching {
                        WidgetFontScale.valueOf(obj.optString("fontScale"))
                    }.getOrDefault(WidgetFontScale.STANDARD),
                    density = runCatching {
                        WidgetDensity.valueOf(obj.optString("density"))
                    }.getOrDefault(WidgetDensity.BALANCED),
                    borderStyle = runCatching {
                        WidgetBorderStyle.valueOf(obj.optString("borderStyle"))
                    }.getOrDefault(WidgetBorderStyle.NONE)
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

    fun configForWidgetFlow(appWidgetId: Int): Flow<WidgetStyleConfig> =
        context.widgetConfigStore.data.map { prefs ->
            val specific = if (appWidgetId != -1) {
                WidgetStyleConfig.fromJson(prefs[instanceKey(appWidgetId)])
            } else {
                null
            }
            specific ?: WidgetStyleConfig.fromJson(prefs[globalKey]) ?: WidgetStyleConfig()
        }

    suspend fun getGlobalConfig(): WidgetStyleConfig = globalConfigFlow.first()

    suspend fun saveGlobalConfig(config: WidgetStyleConfig) {
        context.widgetConfigStore.edit { prefs ->
            prefs[globalKey] = config.toJson()
        }
    }

    suspend fun getConfigForWidget(appWidgetId: Int): WidgetStyleConfig {
        val prefs: Preferences = context.widgetConfigStore.data.first()
        val specific = if (appWidgetId != -1) {
            WidgetStyleConfig.fromJson(prefs[instanceKey(appWidgetId)])
        } else {
            null
        }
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
