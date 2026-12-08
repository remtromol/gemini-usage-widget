package com.local.geminiusage.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.local.geminiusage.data.AppColorSeed
import com.local.geminiusage.data.AppShapeStyle
import com.local.geminiusage.data.AppThemeConfig
import com.local.geminiusage.data.AppThemeMode
import com.local.geminiusage.data.QuotaLevel
import com.local.geminiusage.data.RiskLevel

private val ExpressiveIndigoDark = darkColorScheme(
    primary = Color(0xFFC2C1FF),
    onPrimary = Color(0xFF232178),
    primaryContainer = Color(0xFF3A3990),
    onPrimaryContainer = Color(0xFFE2E0FF),
    secondary = Color(0xFFC8C3DC),
    onSecondary = Color(0xFF302E42),
    secondaryContainer = Color(0xFF474459),
    onSecondaryContainer = Color(0xFFE4DFF9),
    tertiary = Color(0xFFF3B3D2),
    onTertiary = Color(0xFF4C2039),
    tertiaryContainer = Color(0xFF663650),
    onTertiaryContainer = Color(0xFFFFD8E9),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    background = Color(0xFF13131A),
    surface = Color(0xFF13131A),
    surfaceContainerLow = Color(0xFF1B1B23),
    surfaceContainer = Color(0xFF1F1F27),
    surfaceContainerHigh = Color(0xFF2A2932),
    surfaceContainerHighest = Color(0xFF35343D)
)

private val ExpressiveIndigoLight = lightColorScheme(
    primary = Color(0xFF5150AB),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE2E0FF),
    onPrimaryContainer = Color(0xFF0A0664),
    secondary = Color(0xFF5E5C72),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE4DFF9),
    onSecondaryContainer = Color(0xFF1B192C),
    tertiary = Color(0xFF814C68),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD8E9),
    onTertiaryContainer = Color(0xFF340B23),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    background = Color(0xFFFBF8FF),
    surface = Color(0xFFFBF8FF),
    surfaceContainerLow = Color(0xFFF5F2FA),
    surfaceContainer = Color(0xFFEFECF5),
    surfaceContainerHigh = Color(0xFFE9E6EF),
    surfaceContainerHighest = Color(0xFFE4E1E9)
)

private val ExpressiveBerryDark = darkColorScheme(
    primary = Color(0xFFFFB0CE),
    onPrimary = Color(0xFF5D1138),
    primaryContainer = Color(0xFF7A284F),
    onPrimaryContainer = Color(0xFFFFD9E5),
    secondary = Color(0xFFE2BDC8),
    onSecondary = Color(0xFF422932),
    secondaryContainer = Color(0xFF5A3F49),
    onSecondaryContainer = Color(0xFFFFD9E3),
    tertiary = Color(0xFFF2BA92),
    onTertiary = Color(0xFF49270D),
    tertiaryContainer = Color(0xFF633D21),
    onTertiaryContainer = Color(0xFFFFDCC4),
    background = Color(0xFF191114),
    surface = Color(0xFF191114),
    surfaceContainerLow = Color(0xFF22191C),
    surfaceContainer = Color(0xFF261D20),
    surfaceContainerHigh = Color(0xFF31272A),
    surfaceContainerHighest = Color(0xFF3C3235)
)

private val ExpressiveBerryLight = lightColorScheme(
    primary = Color(0xFF984067),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD9E5),
    onPrimaryContainer = Color(0xFF3E0020),
    secondary = Color(0xFF745660),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFD9E3),
    onSecondaryContainer = Color(0xFF2B151D),
    tertiary = Color(0xFF7D5537),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDCC4),
    onTertiaryContainer = Color(0xFF2F1400),
    background = Color(0xFFFFF8F8),
    surface = Color(0xFFFFF8F8),
    surfaceContainerLow = Color(0xFFFDF0F3),
    surfaceContainer = Color(0xFFF7EAED),
    surfaceContainerHigh = Color(0xFFF1E4E7),
    surfaceContainerHighest = Color(0xFFEBDFE2)
)

private val ExpressiveOceanDark = darkColorScheme(
    primary = Color(0xFF8BCEFF),
    onPrimary = Color(0xFF00344E),
    primaryContainer = Color(0xFF004B6F),
    onPrimaryContainer = Color(0xFFC9E6FF),
    secondary = Color(0xFFB6C9D8),
    onSecondary = Color(0xFF21323E),
    secondaryContainer = Color(0xFF374956),
    onSecondaryContainer = Color(0xFFD2E5F5),
    tertiary = Color(0xFFD0C0E8),
    onTertiary = Color(0xFF362A4B),
    tertiaryContainer = Color(0xFF4D4163),
    onTertiaryContainer = Color(0xFFECDCFF),
    background = Color(0xFF0F1418),
    surface = Color(0xFF0F1418),
    surfaceContainerLow = Color(0xFF171C20),
    surfaceContainer = Color(0xFF1B2024),
    surfaceContainerHigh = Color(0xFF262B2F),
    surfaceContainerHighest = Color(0xFF31353A)
)

private val ExpressiveOceanLight = lightColorScheme(
    primary = Color(0xFF0E6492),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC9E6FF),
    onPrimaryContainer = Color(0xFF001E2F),
    secondary = Color(0xFF4F606E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD2E5F5),
    onSecondaryContainer = Color(0xFF0B1D29),
    tertiary = Color(0xFF65587B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFECDCFF),
    onTertiaryContainer = Color(0xFF201534),
    background = Color(0xFFF6FAFE),
    surface = Color(0xFFF6FAFE),
    surfaceContainerLow = Color(0xFFF0F4F8),
    surfaceContainer = Color(0xFFEAEFF3),
    surfaceContainerHigh = Color(0xFFE5E9ED),
    surfaceContainerHighest = Color(0xFFDFE3E7)
)

private val ExpressiveTerracottaDark = darkColorScheme(
    primary = Color(0xFFFFB59C),
    onPrimary = Color(0xFF5A1C07),
    primaryContainer = Color(0xFF77321B),
    onPrimaryContainer = Color(0xFFFFDBD0),
    secondary = Color(0xFFE6BEAF),
    onSecondary = Color(0xFF442A20),
    secondaryContainer = Color(0xFF5D4035),
    onSecondaryContainer = Color(0xFFFFDBD0),
    tertiary = Color(0xFFD8C68D),
    onTertiary = Color(0xFF3B2F05),
    tertiaryContainer = Color(0xFF534519),
    onTertiaryContainer = Color(0xFFF5E2A7),
    background = Color(0xFF1A110F),
    surface = Color(0xFF1A110F),
    surfaceContainerLow = Color(0xFF231917),
    surfaceContainer = Color(0xFF271D1B),
    surfaceContainerHigh = Color(0xFF322725),
    surfaceContainerHighest = Color(0xFF3D322F)
)

private val ExpressiveTerracottaLight = lightColorScheme(
    primary = Color(0xFF954930),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDBD0),
    onPrimaryContainer = Color(0xFF390C00),
    secondary = Color(0xFF77574C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDBD0),
    onSecondaryContainer = Color(0xFF2C150E),
    tertiary = Color(0xFF6B5D2F),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF5E2A7),
    onTertiaryContainer = Color(0xFF231B00),
    background = Color(0xFFFFF8F6),
    surface = Color(0xFFFFF8F6),
    surfaceContainerLow = Color(0xFFFFF1EC),
    surfaceContainer = Color(0xFFFCEAE4),
    surfaceContainerHigh = Color(0xFFF6E4DE),
    surfaceContainerHighest = Color(0xFFF0DFD9)
)

private val ExpressiveSageDark = darkColorScheme(
    primary = Color(0xFF99D3BA),
    onPrimary = Color(0xFF003828),
    primaryContainer = Color(0xFF15513E),
    onPrimaryContainer = Color(0xFFB5F0D6),
    secondary = Color(0xFFB3CCC0),
    onSecondary = Color(0xFF1F352C),
    secondaryContainer = Color(0xFF354B42),
    onSecondaryContainer = Color(0xFFCFE9DC),
    tertiary = Color(0xFFA7CCE0),
    onTertiary = Color(0xFF0A3445),
    tertiaryContainer = Color(0xFF264B5C),
    onTertiaryContainer = Color(0xFFC3E8FC),
    background = Color(0xFF0F1512),
    surface = Color(0xFF0F1512),
    surfaceContainerLow = Color(0xFF171D1A),
    surfaceContainer = Color(0xFF1B211E),
    surfaceContainerHigh = Color(0xFF262B28),
    surfaceContainerHighest = Color(0xFF313633)
)

private val ExpressiveSageLight = lightColorScheme(
    primary = Color(0xFF326A56),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB5F0D6),
    onPrimaryContainer = Color(0xFF002116),
    secondary = Color(0xFF4C6359),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCFE9DC),
    onSecondaryContainer = Color(0xFF092017),
    tertiary = Color(0xFF3F6375),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC3E8FC),
    onTertiaryContainer = Color(0xFF001F2B),
    background = Color(0xFFF5FBF7),
    surface = Color(0xFFF5FBF7),
    surfaceContainerLow = Color(0xFFEFF5F1),
    surfaceContainer = Color(0xFFEAEFEB),
    surfaceContainerHigh = Color(0xFFE4EAE6),
    surfaceContainerHighest = Color(0xFFDEE4E0)
)

private val MonochromeInkDark = darkColorScheme(
    primary = Color(0xFFE2E8F0),
    onPrimary = Color(0xFF111827),
    primaryContainer = Color(0xFF334155),
    onPrimaryContainer = Color(0xFFF1F5F9),
    secondary = Color(0xFFCBD5E1),
    onSecondary = Color(0xFF1E293B),
    secondaryContainer = Color(0xFF334155),
    onSecondaryContainer = Color(0xFFE2E8F0),
    tertiary = Color(0xFF94A3B8),
    onTertiary = Color(0xFF0F172A),
    tertiaryContainer = Color(0xFF1E293B),
    onTertiaryContainer = Color(0xFFCBD5E1),
    background = Color(0xFF0F1115),
    surface = Color(0xFF0F1115),
    surfaceContainerLow = Color(0xFF16191F),
    surfaceContainer = Color(0xFF1B1F26),
    surfaceContainerHigh = Color(0xFF242933),
    surfaceContainerHighest = Color(0xFF2F3542)
)

private val MonochromeInkLight = lightColorScheme(
    primary = Color(0xFF1E293B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE2E8F0),
    onPrimaryContainer = Color(0xFF0F172A),
    secondary = Color(0xFF475569),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2E8F0),
    onSecondaryContainer = Color(0xFF1E293B),
    tertiary = Color(0xFF64748B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF1F5F9),
    onTertiaryContainer = Color(0xFF1E293B),
    background = Color(0xFFF8FAFC),
    surface = Color(0xFFF8FAFC),
    surfaceContainerLow = Color(0xFFF1F5F9),
    surfaceContainer = Color(0xFFEAEFF5),
    surfaceContainerHigh = Color(0xFFE2E8F0),
    surfaceContainerHighest = Color(0xFFD8E0EA)
)

private fun ColorScheme.withAmoledBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0B0E),
    surfaceContainer = Color(0xFF101216),
    surfaceContainerHigh = Color(0xFF171A20),
    surfaceContainerHighest = Color(0xFF20242C)
)

private fun shapesFor(style: AppShapeStyle): Shapes = when (style) {
    AppShapeStyle.EXPRESSIVE -> Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(14.dp),
        medium = RoundedCornerShape(20.dp),
        large = RoundedCornerShape(26.dp),
        extraLarge = RoundedCornerShape(32.dp)
    )
    AppShapeStyle.BALANCED -> Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(12.dp),
        large = RoundedCornerShape(16.dp),
        extraLarge = RoundedCornerShape(24.dp)
    )
    AppShapeStyle.CRISP -> Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(6.dp),
        medium = RoundedCornerShape(8.dp),
        large = RoundedCornerShape(10.dp),
        extraLarge = RoundedCornerShape(14.dp)
    )
}

@Composable
fun GeminiUsageTheme(
    themeConfig: AppThemeConfig = AppThemeConfig(),
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeConfig.themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val baseScheme = when (themeConfig.colorSeed) {
        AppColorSeed.DYNAMIC -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val context = LocalContext.current
                if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (useDark) ExpressiveIndigoDark else ExpressiveIndigoLight
            }
        }
        AppColorSeed.EXPRESSIVE_INDIGO -> if (useDark) ExpressiveIndigoDark else ExpressiveIndigoLight
        AppColorSeed.EXPRESSIVE_BERRY -> if (useDark) ExpressiveBerryDark else ExpressiveBerryLight
        AppColorSeed.EXPRESSIVE_OCEAN -> if (useDark) ExpressiveOceanDark else ExpressiveOceanLight
        AppColorSeed.EXPRESSIVE_TERRACOTTA -> if (useDark) ExpressiveTerracottaDark else ExpressiveTerracottaLight
        AppColorSeed.EXPRESSIVE_SAGE -> if (useDark) ExpressiveSageDark else ExpressiveSageLight
        AppColorSeed.MONOCHROME_INK -> if (useDark) MonochromeInkDark else MonochromeInkLight
    }

    val finalScheme = if (useDark && themeConfig.amoledDark) {
        baseScheme.withAmoledBlack()
    } else {
        baseScheme
    }

    MaterialTheme(
        colorScheme = finalScheme,
        shapes = shapesFor(themeConfig.shapeStyle),
        content = content
    )
}

/**
 * Global M3E-harmonized quota colors:
 * - HIGH -> primary (matches active M3E / Monet scheme instead of clashing hardcoded green)
 * - MEDIUM -> tertiary
 * - LOW -> error
 */
@Composable
fun quotaStatusColor(level: QuotaLevel): Color = when (level) {
    QuotaLevel.HIGH -> MaterialTheme.colorScheme.primary
    QuotaLevel.MEDIUM -> MaterialTheme.colorScheme.tertiary
    QuotaLevel.LOW -> MaterialTheme.colorScheme.error
    QuotaLevel.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
}

/**
 * Global M3E-harmonized forecast risk colors:
 * - LOW risk -> primary
 * - MODERATE risk -> tertiary
 * - HIGH / DEPLETED -> error
 */
@Composable
fun riskStatusColor(level: RiskLevel): Color = when (level) {
    RiskLevel.LOW -> MaterialTheme.colorScheme.primary
    RiskLevel.MODERATE -> MaterialTheme.colorScheme.tertiary
    RiskLevel.HIGH, RiskLevel.DEPLETED -> MaterialTheme.colorScheme.error
}
