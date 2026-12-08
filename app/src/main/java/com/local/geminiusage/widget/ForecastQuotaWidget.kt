package com.local.geminiusage.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageAnalytics
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.data.WidgetConfigRepository
import com.local.geminiusage.data.WidgetStyleConfig
import com.local.geminiusage.data.WindowForecast
import com.local.geminiusage.data.WindowKind

/**
 * Variant 4: Responsive Forecast Dashboard Widget (Side-by-side Session | Weekly + Run-Out ETA).
 */
class ForecastQuotaWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(WidgetBreakpoints.ALL)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appContext = context.applicationContext
        val usageRepo = UsageRepository(appContext)
        val configRepo = WidgetConfigRepository(appContext)
        val initialSnapshot = usageRepo.getSnapshot()
        val initialStyle = configRepo.getGlobalConfig()

        provideContent {
            val snapshot by usageRepo.usageFlow.collectAsState(initial = initialSnapshot)
            val style by configRepo.globalConfigFlow.collectAsState(initial = initialStyle)
            val now = remember(snapshot.lastUpdatedMillis, style) { System.currentTimeMillis() }
            val (sessionForecast, weeklyForecast) = remember(snapshot, now) {
                computeForecasts(snapshot, now)
            }
            GlanceTheme {
                ForecastWidgetBody(
                    snapshot = snapshot,
                    style = style,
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
    style: WidgetStyleConfig,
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

    StyledWidgetContainer(
        style = style,
        horizontalPadDp = if (isWide) 12 else 10,
        verticalPadDp = if (isTall) 10 else 7
    ) {
        if (snapshot.status == SyncStatus.SIGN_IN_REQUIRED) {
            SignInRequiredContent(detailed = isWide, style = style)
        } else {
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WidgetHeaderRow(
                    title = if (isWide) "Gemini Forecast" else "Forecast",
                    updatedText = snapshot.formattedLastUpdated(nowMillis),
                    showUpdated = isWide,
                    iconSizeDp = 15,
                    style = style
                )

                Spacer(modifier = GlanceModifier.height(if (isTall) 6.dp else 4.dp))

                if (isWide) {
                    HorizontalDualTilesRow(
                        snapshot = snapshot,
                        style = style,
                        valueFontSp = 14,
                        barHeightDp = 6,
                        showReset = isTall,
                        showWordSuffix = false
                    )
                } else {
                    PillBarRow(
                        tag = "S",
                        percent = snapshot.sessionRemainingPercent,
                        barColor = quotaColorProvider(snapshot.sessionLevel, style.accentPalette, WindowKind.SESSION),
                        style = style
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    PillBarRow(
                        tag = "W",
                        percent = snapshot.weeklyRemainingPercent,
                        barColor = quotaColorProvider(snapshot.weeklyLevel, style.accentPalette, WindowKind.WEEKLY),
                        style = style
                    )
                }

                if (isLarge && sessionForecast != null && weeklyForecast != null) {
                    Spacer(modifier = GlanceModifier.height(9.dp))
                    ForecastFooterBlock(sessionForecast, snapshot.sessionResetCountdown, nowMillis, compact = !isWide, style = style)
                    Spacer(modifier = GlanceModifier.height(7.dp))
                    ForecastFooterBlock(weeklyForecast, snapshot.weeklyResetCountdown, nowMillis, compact = !isWide, style = style)
                } else if (focusForecast != null && (isTall || isWide)) {
                    Spacer(modifier = GlanceModifier.height(if (isTall) 7.dp else 4.dp))
                    ForecastFooterBlock(focusForecast, focusResetText, nowMillis, compact = !isWide || !isTall, style = style)
                }
            }
        }
    }
}
