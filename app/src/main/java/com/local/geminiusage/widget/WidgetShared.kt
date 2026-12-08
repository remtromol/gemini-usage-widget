package com.local.geminiusage.widget

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider as GlanceColorProvider
import com.local.geminiusage.MainActivity
import com.local.geminiusage.R
import com.local.geminiusage.data.QuotaDisplayMode
import com.local.geminiusage.data.QuotaLevel
import com.local.geminiusage.data.RiskLevel
import com.local.geminiusage.data.UsageAnalytics
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.data.WidgetAccentPalette
import com.local.geminiusage.data.WidgetBorderStyle
import com.local.geminiusage.data.WidgetStyleConfig
import com.local.geminiusage.data.WidgetTapAction
import com.local.geminiusage.data.WidgetThemeStyle
import com.local.geminiusage.data.WindowForecast
import com.local.geminiusage.data.WindowKind
import com.local.geminiusage.worker.SyncScheduler
import kotlin.math.roundToInt

object WidgetBreakpoints {
    val TINY = DpSize(110.dp, 56.dp)          // ~2x1
    val COMPACT_TALL = DpSize(140.dp, 110.dp) // ~2x2
    val WIDE_SHORT = DpSize(240.dp, 56.dp)    // ~4x1
    val WIDE_TALL = DpSize(250.dp, 110.dp)    // ~4x2
    val WIDE_LARGE = DpSize(250.dp, 180.dp)   // ~4x3+

    val ALL = setOf(TINY, COMPACT_TALL, WIDE_SHORT, WIDE_TALL, WIDE_LARGE)
}

object WidgetUpdater {
    suspend fun updateAllWidgets(context: Context) {
        AdaptiveQuotaWidget().updateAll(context)
        GeminiUsageWidget().updateAll(context)
        CompactQuotaWidget().updateAll(context)
        ForecastQuotaWidget().updateAll(context)
        MiniPillWidget().updateAll(context)
        RingGaugeWidget().updateAll(context)
        SparklineQuotaWidget().updateAll(context)
        CustomQuotaWidget().updateAll(context)
        MicroBadgeWidget().updateAll(context)
        DailyBurnBarsWidget().updateAll(context)
        PaceGaugeWidget().updateAll(context)
    }
}

class RefreshUsageAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        SyncScheduler.triggerImmediateSync(context)
    }
}

/**
 * Condenses verbose reset strings so widget cells never clip mid-word:
 * - "Resets in 2 hours 15 minutes" -> "2h 15m"
 * - "Resets on Thursday at 9:00 AM" -> "Thu 9:00 AM"
 * - "Resets tomorrow at 11:30 PM" -> "Tmrw 11:30 PM"
 */
internal fun compactResetLabel(raw: String, prefixWithIn: Boolean = false): String {
    if (raw.isBlank()) return "Reset: --"
    var s = raw.trim()
        .replace(Regex("""^(?:resets?|refreshes?|renews?)\s+(?:on\s+|in\s+|at\s+)?""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\bhours?\b|\bhrs?\b""", RegexOption.IGNORE_CASE), "h")
        .replace(Regex("""\bminutes?\b|\bmins?\b""", RegexOption.IGNORE_CASE), "m")
        .replace(Regex("""\bdays?\b""", RegexOption.IGNORE_CASE), "d")
        .replace(Regex("""\btomorrow\b""", RegexOption.IGNORE_CASE), "Tmrw")
        .replace(Regex("""\bmonday\b""", RegexOption.IGNORE_CASE), "Mon")
        .replace(Regex("""\btuesday\b""", RegexOption.IGNORE_CASE), "Tue")
        .replace(Regex("""\bwednesday\b""", RegexOption.IGNORE_CASE), "Wed")
        .replace(Regex("""\bthursday\b""", RegexOption.IGNORE_CASE), "Thu")
        .replace(Regex("""\bfriday\b""", RegexOption.IGNORE_CASE), "Fri")
        .replace(Regex("""\bsaturday\b""", RegexOption.IGNORE_CASE), "Sat")
        .replace(Regex("""\bsunday\b""", RegexOption.IGNORE_CASE), "Sun")
        .replace(Regex("""\s+at\s+""", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("""(\d+)\s+([dhm]\b)"""), "$1$2")
        .replace(Regex("""\s+"""), " ")
        .trim()
    if (s.isEmpty()) return raw
    return if (prefixWithIn) "↻ $s" else s
}

/**
 * Shared styled widget root container respecting theme style, opacity, corner radius, and tap action.
 */
@Composable
internal fun StyledWidgetContainer(
    style: WidgetStyleConfig,
    horizontalPadDp: Int,
    verticalPadDp: Int,
    transparentBackground: Boolean = false,
    content: @Composable () -> Unit
) {
    val alpha = (style.backgroundAlphaPercent.coerceIn(15, 100) / 100f)
    val hPad = (horizontalPadDp + style.density.padDeltaDp).coerceAtLeast(4)
    val vPad = (verticalPadDp + style.density.padDeltaDp).coerceAtLeast(4)

    val bgModifier = if (transparentBackground) {
        GlanceModifier.background(ColorProvider(day = Color.Transparent, night = Color.Transparent))
    } else {
        when (style.themeStyle) {
            WidgetThemeStyle.DYNAMIC -> {
                if (style.backgroundAlphaPercent >= 98) {
                    GlanceModifier.background(GlanceTheme.colors.widgetBackground)
                } else {
                    GlanceModifier.background(
                        ColorProvider(
                            day = Color(0xFFF4F6FA).copy(alpha = alpha),
                            night = Color(0xFF1A1C20).copy(alpha = alpha)
                        )
                    )
                }
            }
            WidgetThemeStyle.OLED_DARK -> GlanceModifier.background(
                ColorProvider(
                    day = Color(0xFF000000).copy(alpha = alpha),
                    night = Color(0xFF000000).copy(alpha = alpha)
                )
            )
            WidgetThemeStyle.TRANSLUCENT -> GlanceModifier.background(
                ColorProvider(
                    day = Color(0xFFFFFFFF).copy(alpha = (alpha * 0.72f).coerceIn(0.15f, 0.85f)),
                    night = Color(0xFF101318).copy(alpha = (alpha * 0.70f).coerceIn(0.15f, 0.85f))
                )
            )
            WidgetThemeStyle.HIGH_CONTRAST -> GlanceModifier.background(
                ColorProvider(
                    day = Color(0xFF0F172A).copy(alpha = alpha),
                    night = Color(0xFF0B0F19).copy(alpha = alpha)
                )
            )
        }
    }

    val clickAction = when (style.tapAction) {
        WidgetTapAction.OPEN_APP -> actionStartActivity<MainActivity>()
        WidgetTapAction.REFRESH_ONLY -> actionRunCallback<RefreshUsageAction>()
    }

    val borderColor: GlanceColorProvider? = if (transparentBackground) {
        null
    } else {
        when (style.borderStyle) {
            WidgetBorderStyle.NONE -> null
            WidgetBorderStyle.SUBTLE -> ColorProvider(
                day = Color(0x28000000),
                night = Color(0x30FFFFFF)
            )
            WidgetBorderStyle.ACCENT -> quotaColorProvider(QuotaLevel.HIGH, style.accentPalette, WindowKind.SESSION)
        }
    }

    if (borderColor != null) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .appWidgetBackground()
                .background(borderColor)
                .cornerRadius(style.cornerRadiusDp.dp)
                .padding(1.5.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .then(bgModifier)
                    .cornerRadius((style.cornerRadiusDp - 1.5f).coerceAtLeast(6f).dp)
                    .clickable(clickAction)
                    .padding(horizontal = hPad.dp, vertical = vPad.dp),
                contentAlignment = Alignment.Center
            ) {
                content()
            }
        }
    } else {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .appWidgetBackground()
                .then(bgModifier)
                .cornerRadius(style.cornerRadiusDp.dp)
                .clickable(clickAction)
                .padding(horizontal = hPad.dp, vertical = vPad.dp),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

@Composable
internal fun InnerTileCard(
    style: WidgetStyleConfig,
    padHorizontalDp: Int = 9,
    padVerticalDp: Int = 7,
    modifier: GlanceModifier = GlanceModifier,
    content: @Composable () -> Unit
) {
    val tileBg = when (style.themeStyle) {
        WidgetThemeStyle.OLED_DARK -> ColorProvider(
            day = Color(0xFF121418),
            night = Color(0xFF121418)
        )
        WidgetThemeStyle.HIGH_CONTRAST -> ColorProvider(
            day = Color(0xFF1E293B),
            night = Color(0xFF161E2E)
        )
        WidgetThemeStyle.TRANSLUCENT -> ColorProvider(
            day = Color(0x14000000),
            night = Color(0x1FFFFFFF)
        )
        WidgetThemeStyle.DYNAMIC -> ColorProvider(
            day = Color(0x0F000000),
            night = Color(0x18FFFFFF)
        )
    }

    Box(
        modifier = modifier
            .background(tileBg)
            .cornerRadius(14.dp)
            .padding(horizontal = padHorizontalDp.dp, vertical = padVerticalDp.dp),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
internal fun primaryTextColor(style: WidgetStyleConfig): GlanceColorProvider = when (style.themeStyle) {
    WidgetThemeStyle.OLED_DARK, WidgetThemeStyle.HIGH_CONTRAST ->
        ColorProvider(day = Color(0xFFF8FAFC), night = Color(0xFFF8FAFC))
    else -> GlanceTheme.colors.onSurface
}

@Composable
internal fun secondaryTextColor(style: WidgetStyleConfig): GlanceColorProvider = when (style.themeStyle) {
    WidgetThemeStyle.OLED_DARK, WidgetThemeStyle.HIGH_CONTRAST ->
        ColorProvider(day = Color(0xFF94A3B8), night = Color(0xFF94A3B8))
    else -> GlanceTheme.colors.onSurfaceVariant
}

@Composable
internal fun RefreshIconButton(
    iconSizeDp: Int = 15,
    tint: GlanceColorProvider? = null
) {
    val iconTint = tint ?: GlanceTheme.colors.onSurfaceVariant
    Box(
        modifier = GlanceModifier
            .size((iconSizeDp + 8).dp)
            .cornerRadius(((iconSizeDp + 8) / 2).dp)
            .clickable(actionRunCallback<RefreshUsageAction>()),
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_refresh),
            contentDescription = "Refresh quota",
            colorFilter = ColorFilter.tint(iconTint),
            modifier = GlanceModifier.size(iconSizeDp.dp)
        )
    }
}

@Composable
internal fun SignInRequiredContent(
    detailed: Boolean,
    style: WidgetStyleConfig = WidgetStyleConfig()
) {
    Column(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Gemini Quota",
            style = TextStyle(
                color = secondaryTextColor(style),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        )
        Spacer(modifier = GlanceModifier.height(4.dp))
        Text(
            text = if (detailed) "Sign in required · Tap to connect" else "Tap to sign in",
            style = TextStyle(
                color = GlanceTheme.colors.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        )
    }
}

@Composable
internal fun WidgetHeaderRow(
    title: String,
    updatedText: String,
    showUpdated: Boolean,
    iconSizeDp: Int = 15,
    style: WidgetStyleConfig = WidgetStyleConfig()
) {
    if (!style.showHeader) return
    val muted = secondaryTextColor(style)
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = style.resolvedTitle(title),
            modifier = GlanceModifier.defaultWeight(),
            maxLines = 1,
            style = TextStyle(
                color = primaryTextColor(style),
                fontSize = style.scaledSp(11).sp,
                fontWeight = FontWeight.Bold
            )
        )
        if (showUpdated && style.showHeaderTimestamp && updatedText.isNotBlank()) {
            Text(
                text = updatedText,
                maxLines = 1,
                style = TextStyle(
                    color = muted,
                    fontSize = style.scaledSp(10).sp
                )
            )
            if (style.showRefreshButton) {
                Spacer(modifier = GlanceModifier.width(4.dp))
            }
        }
        if (style.showRefreshButton) {
            RefreshIconButton(iconSizeDp = iconSizeDp, tint = muted)
        }
    }
}

@Composable
internal fun QuotaMetricBlock(
    label: String,
    percent: Int?,
    level: QuotaLevel,
    resetText: String,
    valueFontSp: Int = 14,
    barHeightDp: Int = 6,
    showReset: Boolean = true,
    showLeftSuffix: Boolean = true,
    style: WidgetStyleConfig = WidgetStyleConfig(),
    windowKind: WindowKind = WindowKind.SESSION,
    modifier: GlanceModifier = GlanceModifier
) {
    val barColor = quotaColorProvider(level, style.accentPalette, windowKind)
    val muted = secondaryTextColor(style)

    Column(modifier = modifier) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1,
                style = TextStyle(
                    color = muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            Text(
                text = style.formatPercentValue(percent, includeWord = showLeftSuffix),
                maxLines = 1,
                style = TextStyle(
                    color = barColor,
                    fontSize = style.scaledSp(valueFontSp).sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
        Spacer(modifier = GlanceModifier.height(4.dp))
        LinearProgressIndicator(
            progress = style.progressFraction(percent),
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(barHeightDp.dp)
                .cornerRadius((barHeightDp / 2).dp),
            color = barColor,
            backgroundColor = trackColorFor(style)
        )
        if (showReset && style.showResetTimers) {
            Spacer(modifier = GlanceModifier.height(3.dp))
            Text(
                text = if (resetText.isBlank()) "Tap to sync" else compactResetLabel(resetText, prefixWithIn = true),
                maxLines = 1,
                style = TextStyle(
                    color = muted,
                    fontSize = 10.sp,
                    textAlign = TextAlign.Start
                )
            )
        }
    }
}

/**
 * Horizontal Side-by-Side Session & Weekly pair wrapped in subtle inner sub-cards.
 */
@Composable
internal fun HorizontalDualTilesRow(
    snapshot: UsageSnapshot,
    style: WidgetStyleConfig,
    valueFontSp: Int = 14,
    barHeightDp: Int = 6,
    showReset: Boolean = true,
    showWordSuffix: Boolean = false
) {
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        InnerTileCard(
            style = style,
            modifier = GlanceModifier.defaultWeight()
        ) {
            QuotaMetricBlock(
                label = "Session",
                percent = snapshot.sessionRemainingPercent,
                level = snapshot.sessionLevel,
                resetText = snapshot.sessionResetCountdown,
                valueFontSp = valueFontSp,
                barHeightDp = barHeightDp,
                showReset = showReset,
                showLeftSuffix = showWordSuffix,
                style = style,
                windowKind = WindowKind.SESSION,
                modifier = GlanceModifier.fillMaxWidth()
            )
        }
        Spacer(modifier = GlanceModifier.width(8.dp))
        InnerTileCard(
            style = style,
            modifier = GlanceModifier.defaultWeight()
        ) {
            QuotaMetricBlock(
                label = "Weekly",
                percent = snapshot.weeklyRemainingPercent,
                level = snapshot.weeklyLevel,
                resetText = snapshot.weeklyResetCountdown,
                valueFontSp = valueFontSp,
                barHeightDp = barHeightDp,
                showReset = showReset,
                showLeftSuffix = showWordSuffix,
                style = style,
                windowKind = WindowKind.WEEKLY,
                modifier = GlanceModifier.fillMaxWidth()
            )
        }
    }
}

@Composable
internal fun PillBarRow(
    tag: String,
    percent: Int?,
    barColor: GlanceColorProvider,
    resetHint: String = "",
    style: WidgetStyleConfig = WidgetStyleConfig()
) {
    val muted = secondaryTextColor(style)
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = tag,
            style = TextStyle(
                color = muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        )
        Spacer(modifier = GlanceModifier.width(6.dp))
        LinearProgressIndicator(
            progress = style.progressFraction(percent),
            modifier = GlanceModifier
                .defaultWeight()
                .height(6.dp)
                .cornerRadius(3.dp),
            color = barColor,
            backgroundColor = trackColorFor(style)
        )
        Spacer(modifier = GlanceModifier.width(6.dp))
        Text(
            text = style.formatPercentValue(percent, includeWord = false),
            style = TextStyle(
                color = barColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        )
        if (resetHint.isNotBlank() && style.showResetTimers) {
            Spacer(modifier = GlanceModifier.width(6.dp))
            Text(
                text = compactResetLabel(resetHint),
                maxLines = 1,
                style = TextStyle(
                    color = muted,
                    fontSize = 10.sp
                )
            )
        }
    }
}

@Composable
internal fun ForecastFooterBlock(
    forecast: WindowForecast,
    resetText: String,
    nowMillis: Long,
    compact: Boolean = false,
    style: WidgetStyleConfig = WidgetStyleConfig()
) {
    if (!style.showForecastFooter) return
    val focusLabel = if (forecast.kind == WindowKind.WEEKLY) "Weekly" else "Session"
    val eta = UsageAnalytics.formatEtaHeadline(forecast, resetText, nowMillis)
    val warn = UsageAnalytics.formatDailyWarning(forecast)
    val estLeft = forecast.projectedRemainingClamped.roundToInt()
    val estText = if (style.displayMode == QuotaDisplayMode.USED) {
        "Est. ${(100 - estLeft).coerceIn(0, 100)}% used"
    } else {
        "Est. $estLeft% left"
    }

    Column(modifier = GlanceModifier.fillMaxWidth()) {
        Text(
            text = "$focusLabel · $eta",
            maxLines = 1,
            style = TextStyle(
                color = riskColorProvider(forecast.riskLevel),
                fontSize = if (compact) 10.sp else 11.sp,
                fontWeight = FontWeight.Bold
            )
        )

        if (!compact && warn != null) {
            Spacer(modifier = GlanceModifier.height(2.dp))
            Text(
                text = warn,
                maxLines = 1,
                style = TextStyle(
                    color = riskColorProvider(forecast.riskLevel),
                    fontSize = 10.sp
                )
            )
        }

        Spacer(modifier = GlanceModifier.height(2.dp))

        val paceText = if (forecast.isDailyWindow) {
            "Pace ${UsageAnalytics.formatDailyRate(forecast.burnRatePerDay)} · Budget ${UsageAnalytics.formatDailyRate(forecast.dailyBudgetPerDay)}"
        } else {
            "Burn ${UsageAnalytics.formatHourlyRate(forecast.burnRatePerHour)} · Safe ${UsageAnalytics.formatHourlyRate(forecast.safePacePerHour)}"
        }

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = estText,
                maxLines = 1,
                style = TextStyle(
                    color = primaryTextColor(style),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            if (!compact) {
                Spacer(modifier = GlanceModifier.width(8.dp))
                Text(
                    text = paceText,
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(
                        color = secondaryTextColor(style),
                        fontSize = 10.sp
                    )
                )
            }
        }
    }
}

internal fun computeForecasts(
    snapshot: UsageSnapshot,
    nowMillis: Long
): Pair<WindowForecast?, WindowForecast?> {
    val session = snapshot.sessionRemainingPercent?.let {
        UsageAnalytics.compute(
            kind = WindowKind.SESSION,
            remainingPercent = it,
            resetsAtMillis = snapshot.sessionResetsAtMillis,
            samples = snapshot.sessionHistory,
            nowMillis = nowMillis
        )
    }
    val weekly = snapshot.weeklyRemainingPercent?.let {
        UsageAnalytics.compute(
            kind = WindowKind.WEEKLY,
            remainingPercent = it,
            resetsAtMillis = snapshot.weeklyResetsAtMillis,
            samples = snapshot.weeklyHistory,
            nowMillis = nowMillis
        )
    }
    return session to weekly
}

internal fun isSystemNightMode(context: Context): Boolean {
    val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    return uiMode == Configuration.UI_MODE_NIGHT_YES
}

internal fun resolveAccentColorArgb(
    context: Context,
    level: QuotaLevel,
    palette: WidgetAccentPalette,
    kind: WindowKind,
    themeStyle: WidgetThemeStyle
): Int {
    val dark = themeStyle == WidgetThemeStyle.OLED_DARK ||
        themeStyle == WidgetThemeStyle.HIGH_CONTRAST ||
        isSystemNightMode(context)

    val c = when (palette) {
        WidgetAccentPalette.MATERIAL_EXPRESSIVE -> when (level) {
            QuotaLevel.HIGH -> if (kind == WindowKind.SESSION) {
                if (dark) Color(0xFFC2C1FF) else Color(0xFF5150AB)
            } else {
                if (dark) Color(0xFFC8C3DC) else Color(0xFF5E5C72)
            }
            QuotaLevel.MEDIUM -> if (dark) Color(0xFFF3B3D2) else Color(0xFF814C68)
            QuotaLevel.LOW -> if (dark) Color(0xFFFFB4AB) else Color(0xFFBA1A1A)
            QuotaLevel.UNKNOWN -> if (dark) Color(0xFF9AA0A6) else Color(0xFF5F6368)
        }
        WidgetAccentPalette.TRAFFIC_LIGHT -> when (level) {
            QuotaLevel.HIGH -> if (dark) Color(0xFF66BB6A) else Color(0xFF2E7D32)
            QuotaLevel.MEDIUM -> if (dark) Color(0xFFFFB74D) else Color(0xFFEF6C00)
            QuotaLevel.LOW -> if (dark) Color(0xFFEF5350) else Color(0xFFC62828)
            QuotaLevel.UNKNOWN -> if (dark) Color(0xFF9AA0A6) else Color(0xFF5F6368)
        }
        WidgetAccentPalette.GEMINI_BLUE -> when (level) {
            QuotaLevel.LOW -> if (dark) Color(0xFFFF8A80) else Color(0xFFD32F2F)
            else -> if (kind == WindowKind.SESSION) {
                if (dark) Color(0xFF8AB4F8) else Color(0xFF1A73E8)
            } else {
                if (dark) Color(0xFFC58AF9) else Color(0xFF7B1FA2)
            }
        }
        WidgetAccentPalette.EMERALD_TEAL -> when (level) {
            QuotaLevel.LOW -> if (dark) Color(0xFFFF8A65) else Color(0xFFD84315)
            else -> if (kind == WindowKind.SESSION) {
                if (dark) Color(0xFF4DB6AC) else Color(0xFF00796B)
            } else {
                if (dark) Color(0xFF81C995) else Color(0xFF2E7D32)
            }
        }
        WidgetAccentPalette.MONOCHROME -> {
            if (dark) Color(0xFFE2E8F0) else Color(0xFF1E293B)
        }
        WidgetAccentPalette.WARM_AMBER -> when (level) {
            QuotaLevel.LOW -> if (dark) Color(0xFFFF7043) else Color(0xFFD84315)
            else -> if (kind == WindowKind.SESSION) {
                if (dark) Color(0xFFFFB74D) else Color(0xFFE65100)
            } else {
                if (dark) Color(0xFFFFD54F) else Color(0xFFF57F17)
            }
        }
        WidgetAccentPalette.SUNSET_CORAL -> when (level) {
            QuotaLevel.LOW -> if (dark) Color(0xFFFF5252) else Color(0xFFC62828)
            else -> if (kind == WindowKind.SESSION) {
                if (dark) Color(0xFFFF8A80) else Color(0xFFD81B60)
            } else {
                if (dark) Color(0xFFFFAB91) else Color(0xFFE64A19)
            }
        }
        WidgetAccentPalette.NORD_FROST -> when (level) {
            QuotaLevel.LOW -> if (dark) Color(0xFFBF616A) else Color(0xFFB71C1C)
            else -> if (kind == WindowKind.SESSION) {
                if (dark) Color(0xFF88C0D0) else Color(0xFF0277BD)
            } else {
                if (dark) Color(0xFF81A1C1) else Color(0xFF283593)
            }
        }
        WidgetAccentPalette.TERMINAL_GREEN -> when (level) {
            QuotaLevel.LOW -> if (dark) Color(0xFFFF5252) else Color(0xFFC62828)
            else -> if (kind == WindowKind.SESSION) {
                if (dark) Color(0xFF00E676) else Color(0xFF00C853)
            } else {
                if (dark) Color(0xFF69F0AE) else Color(0xFF2E7D32)
            }
        }
    }
    return c.toArgb()
}

internal fun resolveRiskColorArgb(context: Context, risk: RiskLevel, themeStyle: WidgetThemeStyle): Int {
    val dark = themeStyle == WidgetThemeStyle.OLED_DARK ||
        themeStyle == WidgetThemeStyle.HIGH_CONTRAST ||
        isSystemNightMode(context)
    val c = when (risk) {
        RiskLevel.LOW -> if (dark) Color(0xFF66BB6A) else Color(0xFF2E7D32)
        RiskLevel.MODERATE -> if (dark) Color(0xFFFFB74D) else Color(0xFFEF6C00)
        RiskLevel.HIGH, RiskLevel.DEPLETED -> if (dark) Color(0xFFEF5350) else Color(0xFFC62828)
    }
    return c.toArgb()
}

internal fun resolveTrackArgb(context: Context, style: WidgetStyleConfig): Int {
    val dark = style.themeStyle == WidgetThemeStyle.OLED_DARK ||
        style.themeStyle == WidgetThemeStyle.HIGH_CONTRAST ||
        isSystemNightMode(context)
    return (if (dark) Color(0x33FFFFFF) else Color(0x22000000)).toArgb()
}

internal fun resolvePrimaryTextArgb(context: Context, style: WidgetStyleConfig): Int {
    val dark = style.themeStyle == WidgetThemeStyle.OLED_DARK ||
        style.themeStyle == WidgetThemeStyle.HIGH_CONTRAST ||
        isSystemNightMode(context)
    return (if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A)).toArgb()
}

internal fun resolveSecondaryTextArgb(context: Context, style: WidgetStyleConfig): Int {
    val dark = style.themeStyle == WidgetThemeStyle.OLED_DARK ||
        style.themeStyle == WidgetThemeStyle.HIGH_CONTRAST ||
        isSystemNightMode(context)
    return (if (dark) Color(0xFF94A3B8) else Color(0xFF475569)).toArgb()
}

internal fun quotaColorProvider(
    level: QuotaLevel,
    palette: WidgetAccentPalette = WidgetAccentPalette.MATERIAL_EXPRESSIVE,
    kind: WindowKind = WindowKind.SESSION
): GlanceColorProvider = when (palette) {
    WidgetAccentPalette.MATERIAL_EXPRESSIVE -> when (level) {
        QuotaLevel.HIGH -> if (kind == WindowKind.SESSION) {
            ColorProvider(day = Color(0xFF5150AB), night = Color(0xFFC2C1FF))
        } else {
            ColorProvider(day = Color(0xFF5E5C72), night = Color(0xFFC8C3DC))
        }
        QuotaLevel.MEDIUM -> ColorProvider(day = Color(0xFF814C68), night = Color(0xFFF3B3D2))
        QuotaLevel.LOW -> ColorProvider(day = Color(0xFFBA1A1A), night = Color(0xFFFFB4AB))
        QuotaLevel.UNKNOWN -> ColorProvider(day = Color(0xFF5F6368), night = Color(0xFFBDC1C6))
    }
    WidgetAccentPalette.TRAFFIC_LIGHT -> when (level) {
        QuotaLevel.HIGH -> ColorProvider(day = Color(0xFF2E7D32), night = Color(0xFF66BB6A))
        QuotaLevel.MEDIUM -> ColorProvider(day = Color(0xFFEF6C00), night = Color(0xFFFFB74D))
        QuotaLevel.LOW -> ColorProvider(day = Color(0xFFC62828), night = Color(0xFFEF5350))
        QuotaLevel.UNKNOWN -> ColorProvider(day = Color(0xFF5F6368), night = Color(0xFFBDC1C6))
    }
    WidgetAccentPalette.GEMINI_BLUE -> when (level) {
        QuotaLevel.LOW -> ColorProvider(day = Color(0xFFD32F2F), night = Color(0xFFFF8A80))
        else -> if (kind == WindowKind.SESSION) {
            ColorProvider(day = Color(0xFF1A73E8), night = Color(0xFF8AB4F8))
        } else {
            ColorProvider(day = Color(0xFF7B1FA2), night = Color(0xFFC58AF9))
        }
    }
    WidgetAccentPalette.EMERALD_TEAL -> when (level) {
        QuotaLevel.LOW -> ColorProvider(day = Color(0xFFD84315), night = Color(0xFFFF8A65))
        else -> if (kind == WindowKind.SESSION) {
            ColorProvider(day = Color(0xFF00796B), night = Color(0xFF4DB6AC))
        } else {
            ColorProvider(day = Color(0xFF2E7D32), night = Color(0xFF81C995))
        }
    }
    WidgetAccentPalette.MONOCHROME ->
        ColorProvider(day = Color(0xFF1E293B), night = Color(0xFFE2E8F0))
    WidgetAccentPalette.WARM_AMBER -> when (level) {
        QuotaLevel.LOW -> ColorProvider(day = Color(0xFFD84315), night = Color(0xFFFF7043))
        else -> if (kind == WindowKind.SESSION) {
            ColorProvider(day = Color(0xFFE65100), night = Color(0xFFFFB74D))
        } else {
            ColorProvider(day = Color(0xFFF57F17), night = Color(0xFFFFD54F))
        }
    }
    WidgetAccentPalette.SUNSET_CORAL -> when (level) {
        QuotaLevel.LOW -> ColorProvider(day = Color(0xFFC62828), night = Color(0xFFFF5252))
        else -> if (kind == WindowKind.SESSION) {
            ColorProvider(day = Color(0xFFD81B60), night = Color(0xFFFF8A80))
        } else {
            ColorProvider(day = Color(0xFFE64A19), night = Color(0xFFFFAB91))
        }
    }
    WidgetAccentPalette.NORD_FROST -> when (level) {
        QuotaLevel.LOW -> ColorProvider(day = Color(0xFFB71C1C), night = Color(0xFFBF616A))
        else -> if (kind == WindowKind.SESSION) {
            ColorProvider(day = Color(0xFF0277BD), night = Color(0xFF88C0D0))
        } else {
            ColorProvider(day = Color(0xFF283593), night = Color(0xFF81A1C1))
        }
    }
    WidgetAccentPalette.TERMINAL_GREEN -> when (level) {
        QuotaLevel.LOW -> ColorProvider(day = Color(0xFFC62828), night = Color(0xFFFF5252))
        else -> if (kind == WindowKind.SESSION) {
            ColorProvider(day = Color(0xFF00C853), night = Color(0xFF00E676))
        } else {
            ColorProvider(day = Color(0xFF2E7D32), night = Color(0xFF69F0AE))
        }
    }
}

internal fun riskColorProvider(level: RiskLevel) = when (level) {
    RiskLevel.LOW -> ColorProvider(day = Color(0xFF5150AB), night = Color(0xFFC2C1FF))
    RiskLevel.MODERATE -> ColorProvider(day = Color(0xFF814C68), night = Color(0xFFF3B3D2))
    RiskLevel.HIGH, RiskLevel.DEPLETED -> ColorProvider(day = Color(0xFFBA1A1A), night = Color(0xFFFFB4AB))
}

internal fun trackColorFor(style: WidgetStyleConfig): GlanceColorProvider = when (style.themeStyle) {
    WidgetThemeStyle.OLED_DARK, WidgetThemeStyle.HIGH_CONTRAST ->
        ColorProvider(day = Color(0x33FFFFFF), night = Color(0x33FFFFFF))
    else -> TrackColorProvider
}

internal val TrackColorProvider = ColorProvider(day = Color(0x26000000), night = Color(0x33FFFFFF))
