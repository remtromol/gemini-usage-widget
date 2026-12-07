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
 * Variant 4: Responsive Forecast Dashboard Widget.
 */
class ForecastQuotaWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(WidgetBreakpoints.ALL)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = UsageRepository(context).getSnapshot()
        val now = System.currentTimeMillis()
        val (sessionForecast, weeklyForecast) = computeForecasts(snapshot, now)

        provideContent {
            GlanceTheme {
                ForecastWidgetBody(
                    snapshot = snapshot,
                    sessionForecast = sessionForecast,
                    weeklyForecast = weeklyForecast,
                    nowMillis = now
                )
            }
        }
    }
}

class ForecastQuotaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ForecastQuotaWidget()
}

@Composable
private fun ForecastWidgetBody(
    snapshot: UsageSnapshot,
    sessionForecast: WindowForecast?,
    weeklyForecast: WindowForecast?,
    nowMillis: Long
) {
    val size = LocalSize.current
    val isWide = size.width >= 200.dp
    val isTall = size.height >= 95.dp
    val isLarge = size.height >= 160.dp

    val focusForecast = UsageAnalytics.pickFocusForecast(sessionForecast, weeklyForecast)
    val focusResetText = if (focusForecast?.kind == WindowKind.WEEKLY) {
        snapshot.weeklyResetCountdown
    } else {
        snapshot.sessionResetCountdown
    }

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(22.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(horizontal = if (isWide) 14.dp else 10.dp, vertical = if (isTall) 11.dp else 7.dp),
        contentAlignment = Alignment.Center
    ) {
        if (snapshot.status == SyncStatus.SIGN_IN_REQUIRED) {
            SignInRequiredContent(detailed = isWide)
        } else {
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WidgetHeaderRow(
                    title = if (isWide) "Gemini Forecast" else "Forecast",
                    updatedText = snapshot.formattedLastUpdated(nowMillis),
                    showUpdated = isWide,
                    iconSizeDp = 15
                )

                Spacer(modifier = GlanceModifier.height(if (isTall) 6.dp else 4.dp))

                if (isWide) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        QuotaMetricBlock(
                            label = "Session",
                            percent = snapshot.sessionRemainingPercent,
                            level = snapshot.sessionLevel,
                            resetText = snapshot.sessionResetCountdown,
                            valueFontSp = 14,
                            barHeightDp = 6,
                            showReset = isTall,
                            showLeftSuffix = false,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        if (snapshot.hasWeekly) {
                            Spacer(modifier = GlanceModifier.width(12.dp))
                            QuotaMetricBlock(
                                label = "Weekly",
                                percent = snapshot.weeklyRemainingPercent,
                                level = snapshot.weeklyLevel,
                                resetText = snapshot.weeklyResetCountdown,
                                valueFontSp = 14,
                                barHeightDp = 6,
                                showReset = isTall,
                                showLeftSuffix = false,
                                modifier = GlanceModifier.defaultWeight()
                            )
                        }
                    }
                } else {
                    PillBarRow("S", snapshot.sessionRemainingPercent, quotaColorProvider(snapshot.sessionLevel))
                    if (snapshot.hasWeekly) {
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        PillBarRow("W", snapshot.weeklyRemainingPercent, quotaColorProvider(snapshot.weeklyLevel))
                    }
                }

                if (isLarge && sessionForecast != null && weeklyForecast != null) {
                    Spacer(modifier = GlanceModifier.height(10.dp))
                    ForecastFooterBlock(sessionForecast, snapshot.sessionResetCountdown, nowMillis, compact = !isWide)
                    Spacer(modifier = GlanceModifier.height(8.dp))
                    ForecastFooterBlock(weeklyForecast, snapshot.weeklyResetCountdown, nowMillis, compact = !isWide)
                } else if (focusForecast != null && (isTall || isWide)) {
                    Spacer(modifier = GlanceModifier.height(if (isTall) 8.dp else 4.dp))
                    ForecastFooterBlock(focusForecast, focusResetText, nowMillis, compact = !isWide || !isTall)
                }
            }
        }
    }
}
