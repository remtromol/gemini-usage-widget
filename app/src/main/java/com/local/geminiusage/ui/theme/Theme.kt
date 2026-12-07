package com.local.geminiusage.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.local.geminiusage.data.QuotaLevel
import com.local.geminiusage.data.RiskLevel

private val FallbackDarkColors = darkColorScheme(
    primary = Color(0xFF8AB4F8),
    secondary = Color(0xFF81C995),
    tertiary = Color(0xFFFDD663)
)

private val FallbackLightColors = lightColorScheme(
    primary = Color(0xFF1A73E8),
    secondary = Color(0xFF1E8E3E),
    tertiary = Color(0xFFE37400)
)

@Composable
fun GeminiUsageTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FallbackDarkColors
        else -> FallbackLightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}

@Composable
fun quotaStatusColor(level: QuotaLevel): Color {
    val dark = isSystemInDarkTheme()
    return when (level) {
        QuotaLevel.HIGH -> if (dark) Color(0xFF66BB6A) else Color(0xFF2E7D32)
        QuotaLevel.MEDIUM -> if (dark) Color(0xFFFFB74D) else Color(0xFFEF6C00)
        QuotaLevel.LOW -> if (dark) Color(0xFFEF5350) else Color(0xFFC62828)
        QuotaLevel.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

@Composable
fun riskStatusColor(level: RiskLevel): Color {
    val dark = isSystemInDarkTheme()
    return when (level) {
        RiskLevel.LOW -> if (dark) Color(0xFF66BB6A) else Color(0xFF2E7D32)
        RiskLevel.MODERATE -> if (dark) Color(0xFFFFB74D) else Color(0xFFEF6C00)
        RiskLevel.HIGH, RiskLevel.DEPLETED -> if (dark) Color(0xFFEF5350) else Color(0xFFC62828)
    }
}
