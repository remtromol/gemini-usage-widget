package com.local.geminiusage.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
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
import androidx.glance.action.clickable
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.updateAll
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.local.geminiusage.R
import com.local.geminiusage.data.QuotaLevel
import com.local.geminiusage.data.RiskLevel
import com.local.geminiusage.data.UsageAnalytics
import com.local.geminiusage.data.UsageSnapshot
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

@Composable
internal fun RefreshIconButton(iconSizeDp: Int = 16) {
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
            colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
            modifier = GlanceModifier.size(iconSizeDp.dp)
        )
    }
}

@Composable
internal fun SignInRequiredContent(detailed: Boolean) {
    Column(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Gemini Quota",
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        )
        Spacer(modifier = GlanceModifier.height(4.dp))
        Text(
            text = if (detailed) "Sign in required · Tap to open" else "Sign in required",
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
    iconSizeDp: Int = 15
) {
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            modifier = GlanceModifier.defaultWeight(),
            maxLines = 1,
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        )
        if (showUpdated) {
            Text(
                text = updatedText,
                maxLines = 1,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 10.sp
                )
            )
            Spacer(modifier = GlanceModifier.width(4.dp))
        }
        RefreshIconButton(iconSizeDp = iconSizeDp)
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
    modifier: GlanceModifier = GlanceModifier
) {
    val barColor = quotaColorProvider(level)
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
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 11.sp
                )
            )
            Text(
                text = percent?.let { if (showLeftSuffix) "$it% left" else "$it%" } ?: "--%",
                maxLines = 1,
                style = TextStyle(
                    color = barColor,
                    fontSize = valueFontSp.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
        Spacer(modifier = GlanceModifier.height(3.dp))
        LinearProgressIndicator(
            progress = (percent ?: 0) / 100f,
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(barHeightDp.dp)
                .cornerRadius((barHeightDp / 2).dp),
            color = barColor,
            backgroundColor = TrackColorProvider
        )
        if (showReset) {
            Spacer(modifier = GlanceModifier.height(2.dp))
            Text(
                text = resetText.ifBlank { "Tap to sync" },
                maxLines = 1,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 10.sp,
                    textAlign = TextAlign.Start
                )
            )
        }
    }
}

@Composable
internal fun PillBarRow(
    tag: String,
    percent: Int?,
    barColor: androidx.glance.unit.ColorProvider,
    resetHint: String = ""
) {
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = tag,
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        )
        Spacer(modifier = GlanceModifier.width(6.dp))
        LinearProgressIndicator(
            progress = (percent ?: 0) / 100f,
            modifier = GlanceModifier
                .defaultWeight()
                .height(6.dp)
                .cornerRadius(3.dp),
            color = barColor,
            backgroundColor = TrackColorProvider
        )
        Spacer(modifier = GlanceModifier.width(6.dp))
        Text(
            text = percent?.let { "$it%" } ?: "--",
            style = TextStyle(
                color = barColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        )
        if (resetHint.isNotBlank()) {
            Spacer(modifier = GlanceModifier.width(6.dp))
            Text(
                text = resetHint,
                maxLines = 1,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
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
    compact: Boolean = false
) {
    val focusLabel = if (forecast.kind == WindowKind.WEEKLY) "Weekly" else "Session"
    val eta = UsageAnalytics.formatEtaHeadline(forecast, resetText, nowMillis)
    val warn = UsageAnalytics.formatDailyWarning(forecast)
    val estLeft = forecast.projectedRemainingClamped.roundToInt()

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

        Spacer(modifier = GlanceModifier.height(3.dp))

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
                text = "Est. $estLeft% left",
                maxLines = 1,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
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
                        color = GlanceTheme.colors.onSurfaceVariant,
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

internal fun quotaColorProvider(level: QuotaLevel) = when (level) {
    QuotaLevel.HIGH -> ColorProvider(day = Color(0xFF2E7D32), night = Color(0xFF66BB6A))
    QuotaLevel.MEDIUM -> ColorProvider(day = Color(0xFFEF6C00), night = Color(0xFFFFB74D))
    QuotaLevel.LOW -> ColorProvider(day = Color(0xFFC62828), night = Color(0xFFEF5350))
    QuotaLevel.UNKNOWN -> ColorProvider(day = Color(0xFF5F6368), night = Color(0xFFBDC1C6))
}

internal fun riskColorProvider(level: RiskLevel) = when (level) {
    RiskLevel.LOW -> ColorProvider(day = Color(0xFF2E7D32), night = Color(0xFF66BB6A))
    RiskLevel.MODERATE -> ColorProvider(day = Color(0xFFEF6C00), night = Color(0xFFFFB74D))
    RiskLevel.HIGH, RiskLevel.DEPLETED -> ColorProvider(day = Color(0xFFC62828), night = Color(0xFFEF5350))
}

internal val TrackColorProvider = ColorProvider(day = Color(0x26000000), night = Color(0x33FFFFFF))
