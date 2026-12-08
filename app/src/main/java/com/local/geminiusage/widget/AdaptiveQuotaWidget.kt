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
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.width
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageAnalytics
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.data.WidgetConfigRepository
import com.local.geminiusage.data.WidgetStyleConfig
import com.local.geminiusage.data.WindowForecast
import com.local.geminiusage.data.WindowKind

/**
 * Variant 1: Adaptive Widget — morphs smoothly across all launcher sizes:
 *  - ~2x1 (narrow + short): Mini Dual Pill (S & W bars)
 *  - ~2x2 (narrow + tall):  Stacked Dual sub-cards (Session + Weekly + resets)
 *  - ~4x1 (wide + short):   Side-by-side Horizontal Dual Cards (Session | Weekly)
 *  - ~4x2 (wide + tall):    Side-by-side Dual Cards + Focus Forecast
 *  - ~4x3+ (wide + large):  Side-by-side Dual Cards + both Session & Weekly forecasts
 */
class AdaptiveQuotaWidget : GlanceAppWidget() {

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
                AdaptiveWidgetBody(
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

class AdaptiveQuotaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AdaptiveQuotaWidget()
}

@Composable
private fun AdaptiveWidgetBody(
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

    StyledWidgetContainer(
        style = style,
        horizontalPadDp = if (isWide) 12 else 10,
        verticalPadDp = if (isTall) 10 else 7
    ) {
        if (snapshot.status == SyncStatus.SIGN_IN_REQUIRED) {
            SignInRequiredContent(detailed = isWide, style = style)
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
                    PillBarRow(
                        tag = "S",
                        percent = snapshot.sessionRemainingPercent,
                        barColor = quotaColorProvider(snapshot.sessionLevel, style.accentPalette, WindowKind.SESSION),
                        style = style
                    )
                    Spacer(modifier = GlanceModifier.height(5.dp))
                    PillBarRow(
                        tag = "W",
                        percent = snapshot.weeklyRemainingPercent,
                        barColor = quotaColorProvider(snapshot.weeklyLevel, style.accentPalette, WindowKind.WEEKLY),
                        style = style
                    )
                }
                Spacer(modifier = GlanceModifier.width(6.dp))
                RefreshIconButton(iconSizeDp = 14, tint = secondaryTextColor(style))
            }
        } else if (!isWide && isTall) {
            // ~2x2: Stacked Dual cards with compact resets
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WidgetHeaderRow("Gemini", snapshot.formattedLastUpdated(nowMillis), showUpdated = false, iconSizeDp = 14, style = style)
                Spacer(modifier = GlanceModifier.height(5.dp))
                InnerTileCard(style = style, padHorizontalDp = 8, padVerticalDp = 6) {
                    QuotaMetricBlock(
                        label = "Session",
                        percent = snapshot.sessionRemainingPercent,
                        level = snapshot.sessionLevel,
                        resetText = snapshot.sessionResetCountdown,
                        valueFontSp = 13,
                        barHeightDp = 6,
                        showLeftSuffix = false,
                        style = style,
                        windowKind = WindowKind.SESSION
                    )
                }
                Spacer(modifier = GlanceModifier.height(6.dp))
                InnerTileCard(style = style, padHorizontalDp = 8, padVerticalDp = 6) {
                    QuotaMetricBlock(
                        label = "Weekly",
                        percent = snapshot.weeklyRemainingPercent,
                        level = snapshot.weeklyLevel,
                        resetText = snapshot.weeklyResetCountdown,
                        valueFontSp = 13,
                        barHeightDp = 6,
                        showLeftSuffix = false,
                        style = style,
                        windowKind = WindowKind.WEEKLY
                    )
                }
            }
        } else if (isWide && !isTall) {
            // ~4x1: Always side-by-side Session | Weekly tiles
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WidgetHeaderRow("Gemini Quota", snapshot.formattedLastUpdated(nowMillis), showUpdated = true, iconSizeDp = 14, style = style)
                Spacer(modifier = GlanceModifier.height(4.dp))
                HorizontalDualTilesRow(
                    snapshot = snapshot,
                    style = style,
                    valueFontSp = 13,
                    barHeightDp = 6,
                    showReset = true,
                    showWordSuffix = false
                )
            }
        } else {
            // ~4x2 or ~4x3+: Side-by-side Dual Tiles + Forecast Dashboard
            val focus = UsageAnalytics.pickFocusForecast(sessionForecast, weeklyForecast)
            val focusReset = if (focus?.kind == WindowKind.WEEKLY) snapshot.weeklyResetCountdown else snapshot.sessionResetCountdown

            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WidgetHeaderRow("Gemini Forecast", snapshot.formattedLastUpdated(nowMillis), showUpdated = true, iconSizeDp = 15, style = style)
                Spacer(modifier = GlanceModifier.height(6.dp))
                HorizontalDualTilesRow(
                    snapshot = snapshot,
                    style = style,
                    valueFontSp = 15,
                    barHeightDp = 7,
                    showReset = true,
                    showWordSuffix = true
                )

                if (isLarge && sessionForecast != null && weeklyForecast != null) {
                    Spacer(modifier = GlanceModifier.height(9.dp))
                    ForecastFooterBlock(sessionForecast, snapshot.sessionResetCountdown, nowMillis, compact = false, style = style)
                    Spacer(modifier = GlanceModifier.height(7.dp))
                    ForecastFooterBlock(weeklyForecast, snapshot.weeklyResetCountdown, nowMillis, compact = false, style = style)
                } else if (focus != null) {
                    Spacer(modifier = GlanceModifier.height(8.dp))
                    ForecastFooterBlock(focus, focusReset, nowMillis, compact = false, style = style)
                }
            }
        }
    }
}
