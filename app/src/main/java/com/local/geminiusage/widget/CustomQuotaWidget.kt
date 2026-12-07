package com.local.geminiusage.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageAnalytics
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.data.WidgetConfigRepository
import com.local.geminiusage.data.WidgetGaugeVisual
import com.local.geminiusage.data.WidgetStyleConfig
import com.local.geminiusage.data.WidgetWindowFilter
import com.local.geminiusage.data.WindowForecast
import com.local.geminiusage.data.WindowKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Variant 8: Fully Customizable Reconfigurable Widget ("Custom Studio").
 *
 * Each placed home-screen instance stores its own [WidgetStyleConfig] keyed by appWidgetId
 * and supports Android's long-press -> Reconfigure flow via WidgetConfigActivity.
 */
class CustomQuotaWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(WidgetBreakpoints.ALL)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = runCatching {
            GlanceAppWidgetManager(context).getAppWidgetId(id)
        }.getOrDefault(-1)

        val snapshot = UsageRepository(context).getSnapshot()
        val style = WidgetConfigRepository(context).getConfigForWidget(appWidgetId)
        val now = System.currentTimeMillis()
        val (sessionForecast, weeklyForecast) = computeForecasts(snapshot, now)

        val activeForecast = when (style.windowFilter) {
            WidgetWindowFilter.SESSION_ONLY -> sessionForecast
            WidgetWindowFilter.WEEKLY_ONLY -> weeklyForecast
            else -> UsageAnalytics.pickFocusForecast(sessionForecast, weeklyForecast)
        }

        val ringBitmaps = if (style.gaugeVisual == WidgetGaugeVisual.CIRCULAR_RINGS) {
            prepareRingBitmaps(context, snapshot, style)
        } else null

        val sparkBitmap = if (style.gaugeVisual == WidgetGaugeVisual.SPARKLINE_CARD && activeForecast != null) {
            val lineArgb = resolveRiskColorArgb(context, activeForecast.riskLevel, style.themeStyle)
            val guideArgb = resolveTrackArgb(context, style)
            WidgetBitmapRenderer.renderSparkline(
                forecast = activeForecast,
                lineColorArgb = lineArgb,
                guideColorArgb = guideArgb,
                widthPx = 460,
                heightPx = 128
            )
        } else null

        val dailyBarsBitmap = if (style.gaugeVisual == WidgetGaugeVisual.DAILY_BURN_BARS) {
            prepareDailyBarsBitmap(context, snapshot, weeklyForecast, style, now)
        } else null

        val paceGaugeBitmap = if (style.gaugeVisual == WidgetGaugeVisual.PACE_SPEEDOMETER) {
            preparePaceGaugeBitmap(context, activeForecast, style)
        } else null

        provideContent {
            GlanceTheme {
                CustomQuotaWidgetBody(
                    snapshot = snapshot,
                    style = style,
                    focusForecast = activeForecast,
                    weeklyForecast = weeklyForecast,
                    ringBitmaps = ringBitmaps,
                    sparkBitmap = sparkBitmap,
                    dailyBarsBitmap = dailyBarsBitmap,
                    paceGaugeBitmap = paceGaugeBitmap,
                    nowMillis = now
                )
            }
        }
    }
}

class CustomQuotaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CustomQuotaWidget()

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val repo = WidgetConfigRepository(context.applicationContext)
        CoroutineScope(Dispatchers.IO).launch {
            appWidgetIds.forEach { id -> repo.deleteConfigForWidget(id) }
        }
    }
}

@Composable
private fun CustomQuotaWidgetBody(
    snapshot: UsageSnapshot,
    style: WidgetStyleConfig,
    focusForecast: WindowForecast?,
    weeklyForecast: WindowForecast?,
    ringBitmaps: RingBitmaps?,
    sparkBitmap: Bitmap?,
    dailyBarsBitmap: Bitmap?,
    paceGaugeBitmap: Bitmap?,
    nowMillis: Long
) {
    // Delegate specialized gauge styles cleanly
    if (style.gaugeVisual == WidgetGaugeVisual.CIRCULAR_RINGS && ringBitmaps != null &&
        (style.windowFilter == WidgetWindowFilter.BOTH_HORIZONTAL || style.windowFilter == WidgetWindowFilter.BOTH_STACKED)
    ) {
        RingGaugeWidgetBody(snapshot = snapshot, style = style, bitmaps = ringBitmaps)
        return
    }

    if (style.gaugeVisual == WidgetGaugeVisual.SPARKLINE_CARD) {
        SparklineWidgetBody(
            snapshot = snapshot,
            style = style,
            focusForecast = focusForecast,
            sparkBitmap = sparkBitmap,
            nowMillis = nowMillis
        )
        return
    }

    if (style.gaugeVisual == WidgetGaugeVisual.DAILY_BURN_BARS && dailyBarsBitmap != null) {
        DailyBurnBarsBody(
            snapshot = snapshot,
            style = style,
            weeklyForecast = weeklyForecast,
            barsBitmap = dailyBarsBitmap,
            nowMillis = nowMillis
        )
        return
    }

    if (style.gaugeVisual == WidgetGaugeVisual.PACE_SPEEDOMETER && paceGaugeBitmap != null) {
        PaceGaugeWidgetBody(
            snapshot = snapshot,
            style = style,
            focusForecast = focusForecast,
            gaugeBitmap = paceGaugeBitmap,
            nowMillis = nowMillis
        )
        return
    }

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
        } else {
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val headerTitle = when (style.windowFilter) {
                    WidgetWindowFilter.SESSION_ONLY -> "Gemini Session"
                    WidgetWindowFilter.WEEKLY_ONLY -> "Gemini Weekly"
                    else -> if (isWide) "Gemini Quota" else "Gemini"
                }

                WidgetHeaderRow(
                    title = headerTitle,
                    updatedText = snapshot.formattedLastUpdated(nowMillis),
                    showUpdated = isWide,
                    iconSizeDp = 14,
                    style = style
                )

                Spacer(modifier = GlanceModifier.height(if (isTall) 6.dp else 4.dp))

                when (style.windowFilter) {
                    WidgetWindowFilter.BOTH_HORIZONTAL -> {
                        HorizontalDualTilesRow(
                            snapshot = snapshot,
                            style = style,
                            valueFontSp = if (isWide) 15 else 12,
                            barHeightDp = if (isTall) 7 else 5,
                            showReset = isTall || isWide,
                            showWordSuffix = isWide && isTall
                        )
                    }
                    WidgetWindowFilter.BOTH_STACKED -> {
                        InnerTileCard(style = style, padHorizontalDp = 8, padVerticalDp = 5) {
                            QuotaMetricBlock(
                                label = "Session",
                                percent = snapshot.sessionRemainingPercent,
                                level = snapshot.sessionLevel,
                                resetText = snapshot.sessionResetCountdown,
                                valueFontSp = 13,
                                barHeightDp = 6,
                                showReset = isTall,
                                showLeftSuffix = isWide,
                                style = style,
                                windowKind = WindowKind.SESSION
                            )
                        }
                        Spacer(modifier = GlanceModifier.height(5.dp))
                        InnerTileCard(style = style, padHorizontalDp = 8, padVerticalDp = 5) {
                            QuotaMetricBlock(
                                label = "Weekly",
                                percent = snapshot.weeklyRemainingPercent,
                                level = snapshot.weeklyLevel,
                                resetText = snapshot.weeklyResetCountdown,
                                valueFontSp = 13,
                                barHeightDp = 6,
                                showReset = isTall,
                                showLeftSuffix = isWide,
                                style = style,
                                windowKind = WindowKind.WEEKLY
                            )
                        }
                    }
                    WidgetWindowFilter.SESSION_ONLY -> {
                        if (style.gaugeVisual == WidgetGaugeVisual.CIRCULAR_RINGS && ringBitmaps != null) {
                            InnerTileCard(style = style, modifier = GlanceModifier.fillMaxWidth()) {
                                RingTileContent(
                                    label = "Session",
                                    ringBitmap = ringBitmaps.sessionRing,
                                    ringSizeDp = if (isTall) 64 else 44,
                                    resetText = snapshot.sessionResetCountdown,
                                    showReset = style.showResetTimers,
                                    horizontalCompact = !isTall,
                                    style = style
                                )
                            }
                        } else {
                            InnerTileCard(style = style, modifier = GlanceModifier.fillMaxWidth()) {
                                QuotaMetricBlock(
                                    label = "Session (5h Window)",
                                    percent = snapshot.sessionRemainingPercent,
                                    level = snapshot.sessionLevel,
                                    resetText = snapshot.sessionResetCountdown,
                                    valueFontSp = if (isTall) 18 else 15,
                                    barHeightDp = if (isTall) 8 else 6,
                                    showReset = true,
                                    showLeftSuffix = true,
                                    style = style,
                                    windowKind = WindowKind.SESSION
                                )
                            }
                        }
                    }
                    WidgetWindowFilter.WEEKLY_ONLY -> {
                        if (style.gaugeVisual == WidgetGaugeVisual.CIRCULAR_RINGS && ringBitmaps != null) {
                            InnerTileCard(style = style, modifier = GlanceModifier.fillMaxWidth()) {
                                RingTileContent(
                                    label = "Weekly",
                                    ringBitmap = ringBitmaps.weeklyRing,
                                    ringSizeDp = if (isTall) 64 else 44,
                                    resetText = snapshot.weeklyResetCountdown,
                                    showReset = style.showResetTimers,
                                    horizontalCompact = !isTall,
                                    style = style
                                )
                            }
                        } else {
                            InnerTileCard(style = style, modifier = GlanceModifier.fillMaxWidth()) {
                                QuotaMetricBlock(
                                    label = "Weekly (7d Limit)",
                                    percent = snapshot.weeklyRemainingPercent,
                                    level = snapshot.weeklyLevel,
                                    resetText = snapshot.weeklyResetCountdown,
                                    valueFontSp = if (isTall) 18 else 15,
                                    barHeightDp = if (isTall) 8 else 6,
                                    showReset = true,
                                    showLeftSuffix = true,
                                    style = style,
                                    windowKind = WindowKind.WEEKLY
                                )
                            }
                        }
                    }
                }

                if (sparkBitmap != null && isLarge) {
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    Image(
                        provider = ImageProvider(sparkBitmap),
                        contentDescription = "Usage trend",
                        contentScale = ContentScale.FillBounds,
                        modifier = GlanceModifier.fillMaxWidth().height(48.dp)
                    )
                }

                if (focusForecast != null && style.showForecastFooter && isTall) {
                    val rst = if (focusForecast.kind == WindowKind.WEEKLY) {
                        snapshot.weeklyResetCountdown
                    } else {
                        snapshot.sessionResetCountdown
                    }
                    Spacer(modifier = GlanceModifier.height(7.dp))
                    ForecastFooterBlock(
                        forecast = focusForecast,
                        resetText = rst,
                        nowMillis = nowMillis,
                        compact = !isWide && !isLarge,
                        style = style
                    )
                }
            }
        }
    }
}
