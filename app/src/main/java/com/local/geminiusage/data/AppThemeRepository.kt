package com.local.geminiusage.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.appThemeStore by preferencesDataStore(name = "gemini_app_theme")

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class AppColorSeed(val label: String, val swatchArgb: Long) {
    DYNAMIC("Dynamic (Wallpaper)", 0xFF6750A4),
    EXPRESSIVE_INDIGO("Indigo", 0xFF5B5CE6),
    EXPRESSIVE_BERRY("Berry", 0xFFB02A6F),
    EXPRESSIVE_OCEAN("Ocean", 0xFF006D9E),
    EXPRESSIVE_TERRACOTTA("Terracotta", 0xFFB8522E),
    EXPRESSIVE_SAGE("Sage", 0xFF3E6A58),
    MONOCHROME_INK("Monochrome", 0xFF475569)
}

enum class AppShapeStyle(val label: String) {
    EXPRESSIVE("Expressive"),
    BALANCED("Balanced"),
    CRISP("Crisp")
}

data class AppThemeConfig(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val colorSeed: AppColorSeed = AppColorSeed.DYNAMIC,
    val shapeStyle: AppShapeStyle = AppShapeStyle.EXPRESSIVE,
    val amoledDark: Boolean = false,
    val defaultStartTab: Int = 0,
    val showUsedPercent: Boolean = false
) {
    fun toJson(): String = JSONObject().apply {
        put("themeMode", themeMode.name)
        put("colorSeed", colorSeed.name)
        put("shapeStyle", shapeStyle.name)
        put("amoledDark", amoledDark)
        put("defaultStartTab", defaultStartTab.coerceIn(0, 2))
        put("showUsedPercent", showUsedPercent)
    }.toString()

    companion object {
        fun fromJson(raw: String?): AppThemeConfig {
            if (raw.isNullOrBlank()) return AppThemeConfig()
            return runCatching {
                val obj = JSONObject(raw)
                AppThemeConfig(
                    themeMode = runCatching {
                        AppThemeMode.valueOf(obj.optString("themeMode"))
                    }.getOrDefault(AppThemeMode.SYSTEM),
                    colorSeed = runCatching {
                        AppColorSeed.valueOf(obj.optString("colorSeed"))
                    }.getOrDefault(AppColorSeed.DYNAMIC),
                    shapeStyle = runCatching {
                        AppShapeStyle.valueOf(obj.optString("shapeStyle"))
                    }.getOrDefault(AppShapeStyle.EXPRESSIVE),
                    amoledDark = obj.optBoolean("amoledDark", false),
                    defaultStartTab = obj.optInt("defaultStartTab", 0).coerceIn(0, 2),
                    showUsedPercent = obj.optBoolean("showUsedPercent", false)
                )
            }.getOrDefault(AppThemeConfig())
        }
    }
}

class AppThemeRepository(private val context: Context) {

    private val configKey = stringPreferencesKey("app_theme_config_json")

    val themeFlow: Flow<AppThemeConfig> = context.appThemeStore.data.map { prefs ->
        AppThemeConfig.fromJson(prefs[configKey])
    }

    suspend fun getThemeConfig(): AppThemeConfig = themeFlow.first()

    suspend fun saveThemeConfig(config: AppThemeConfig) {
        context.appThemeStore.edit { prefs ->
            prefs[configKey] = config.toJson()
        }
    }
}
