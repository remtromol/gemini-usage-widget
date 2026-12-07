package com.local.geminiusage.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import com.local.geminiusage.MainActivity
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageAnalytics
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.data.WindowForecast
import com.local.geminiusage.data.WindowKind

/**
 * Variant 1: Adaptive Widget — morphs smoothly across all launcher sizes:
 *  - ~2x1 (narrow + short): Mini Dual Pill (S & W bars)
 *  - ~2x2 (narrow + tall):  Stacked Dual (Session + Weekly + resets)
 *  - ~4x1 (wide + short):   Side-by-side Dual (Session | Weekly)
 *  - ~4x2 (wide + tall):    Forecast Dashboard (Session + Weekly + focus forecast)
 *  - ~4x3+ (wide + large):  Full Forecast Dashboard (both Session + Weekly forecasts)
 */
class AdaptiveQuotaWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(WidgetBreakpoints.ALL)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = UsageRepository(context).getSnapshot()
        val now = System.currentTimeMillis()
        val (sessionForecast, weeklyForecast) = computeForecasts(snapshot, now)

        provideContent {
            GlanceTheme {
                AdaptiveWidgetBody(
                    snapshot = snapshot,
                    sessionForecast = sessionForecast,
                    weeklyForecast = weeklyForecast,
                    nowMillis = now
                )
            }
        }
    }
}

class AdaptiveQuotaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AdaptiveQuotaWidget()
}

@Composable
private fun AdaptiveWidgetBody(
    snapshot: UsageSnapshot,
    sessionForecast: WindowForecast?,
    weeklyForecast: WindowForecast?,
    nowMillis: Long
) {
    val size = LocalSize.current
    val isWide = size.width >= 200.dp
    val isTall = size.height >= 95.dp
    val isLarge = size.height >= 160.dp

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(20.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(horizontal = if (isWide) 14.dp else 10.dp, vertical = if (isTall) 10.dp else 7.dp),
        contentAlignment = Alignment.Center
    ) {
        if (snapshot.status == SyncStatus.SIGN_IN_REQUIRED) {
            SignInRequiredContent(detailed = isWide)
        } else if (!isWide && !isTall) {
            // ~2x1: Ultra-compact dual pill
            Row(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = GlanceModifier.defaultWeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PillBarRow("S", snapshot.sessionRemainingPercent, quotaColorProvider(snapshot.sessionLevel))
                    Spacer(modifier = GlanceModifier.height(5.dp))
                    PillBarRow("W", snapshot.weeklyRemainingPercent, quotaColorProvider(snapshot.weeklyLevel))
                }
                Spacer(modifier = GlanceModifier.width(6.dp))
                RefreshIconButton(iconSizeDp = 14)
            }
        } else if (!isWide && isTall) {
            // ~2x2: Stacked Dual with resets
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WidgetHeaderRow("Gemini", snapshot.formattedLastUpdated(nowMillis), showUpdated = false, iconSizeDp = 14)
                Spacer(modifier = GlanceModifier.height(5.dp))
                QuotaMetricBlock(
                    label = "Session",
                    percent = snapshot.sessionRemainingPercent,
                    level = snapshot.sessionLevel,
                    resetText = snapshot.sessionResetCountdown,
                    valueFontSp = 13,
                    barHeightDp = 6,
                    showLeftSuffix = false
                )
                if (snapshot.hasWeekly) {
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    QuotaMetricBlock(
                        label = "Weekly",
                        percent = snapshot.weeklyRemainingPercent,
                        level = snapshot.weeklyLevel,
                        resetText = snapshot.weeklyResetCountdown,
                        valueFontSp = 13,
                        barHeightDp = 6,
                        showLeftSuffix = false
                    )
                }
            }
        } else if (isWide && !isTall) {
            // ~4x1: Side-by-side Dual
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WidgetHeaderRow("Gemini Quota", snapshot.formattedLastUpdated(nowMillis), showUpdated = true, iconSizeDp = 14)
                Spacer(modifier = GlanceModifier.height(4.dp))
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QuotaMetricBlock(
                        label = "Session",
                        percent = snapshot.sessionRemainingPercent,
                        level = snapshot.sessionLevel,
                        resetText = snapshot.sessionResetCountdown,
                        valueFontSp = 13,
                        barHeightDp = 6,
                        modifier = GlanceModifier.defaultWeight()
                    )
                    if (snapshot.hasWeekly) {
                        Spacer(modifier = GlanceModifier.width(12.dp))
                        QuotaMetricBlock(
                            label = "Weekly",
                            percent = snapshot.weeklyRemainingPercent,
                            level = snapshot.weeklyLevel,
                            resetText = snapshot.weeklyResetCountdown,
                            valueFontSp = 13,
                            barHeightDp = 6,
                            modifier = GlanceModifier.defaultWeight()
                        )
                    }
                }
            }
        } else {
            // ~4x2 or ~4x3+: Full Forecast Dashboard
            val focus = UsageAnalytics.pickFocusForecast(sessionForecast, weeklyForecast)
            val focusReset = if (focus?.kind == WindowKind.WEEKLY) snapshot.weeklyResetCountdown else snapshot.sessionResetCountdown

            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WidgetHeaderRow("Gemini Forecast", snapshot.formattedLastUpdated(nowMillis), showUpdated = true, iconSizeDp = 15)
                Spacer(modifier = GlanceModifier.height(6.dp))
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QuotaMetricBlock(
                        label = "Session",
                        percent = snapshot.sessionRemainingPercent,
                        level = snapshot.sessionLevel,
                        resetText = snapshot.sessionResetCountdown,
                        valueFontSp = 15,
                        barHeightDp = 7,
                        modifier = GlanceModifier.defaultWeight()
                    )
                    if (snapshot.hasWeekly) {
                        Spacer(modifier = GlanceModifier.width(12.dp))
                        QuotaMetricBlock(
                            label = "Weekly",
                            percent = snapshot.weeklyRemainingPercent,
                            level = snapshot.weeklyLevel,
                            resetText = snapshot.weeklyResetCountdown,
                            valueFontSp = 15,
                            barHeightDp = 7,
                            modifier = GlanceModifier.defaultWeight()
                        )
                    }
                }

                if (isLarge && sessionForecast != null && weeklyForecast != null) {
                    Spacer(modifier = GlanceModifier.height(10.dp))
                    ForecastFooterBlock(sessionForecast, snapshot.sessionResetCountdown, nowMillis, compact = false)
                    Spacer(modifier = GlanceModifier.height(8.dp))
                    ForecastFooterBlock(weeklyForecast, snapshot.weeklyResetCountdown, nowMillis, compact = false)
                } else if (focus != null) {
                    Spacer(modifier = GlanceModifier.height(8.dp))
                    ForecastFooterBlock(focus, focusReset, nowMillis, compact = false)
                }
            }
        }
    }
}
