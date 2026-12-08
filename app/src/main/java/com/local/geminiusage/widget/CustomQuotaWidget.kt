package com.local.geminiusage.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.local.geminiusage.data.QuotaLevel
import com.local.geminiusage.data.RiskLevel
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
 * Supports all 10 visual templates, 8 color palettes, header/title/refresh toggles,
 * font scale, padding density, border styles, and instant reactive updates via Flow.
 */
class CustomQuotaWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(WidgetBreakpoints.ALL)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appContext = context.applicationContext
        val appWidgetId = runCatching {
            GlanceAppWidgetManager(appContext).getAppWidgetId(id)
        }.getOrDefault(-1)

        val usageRepo = UsageRepository(appContext)
        val configRepo = WidgetConfigRepository(appContext)
        val initialSnapshot = usageRepo.getSnapshot()
        val initialStyle = configRepo.getConfigForWidget(appWidgetId)

        provideContent {
            val snapshot by usageRepo.usageFlow.collectAsState(initial = initialSnapshot)
            val style by configRepo.configForWidgetFlow(appWidgetId).collectAsState(initial = initialStyle)
            val now = remember(snapshot.lastUpdatedMillis, style) { System.currentTimeMillis() }

            val (sessionForecast, weeklyForecast) = remember(snapshot, now) {
                computeForecasts(snapshot, now)
            }

            val activeForecast = remember(style.windowFilter, sessionForecast, weeklyForecast) {
                when (style.windowFilter) {
                    WidgetWindowFilter.SESSION_ONLY -> sessionForecast
                    WidgetWindowFilter.WEEKLY_ONLY -> weeklyForecast
                    else -> UsageAnalytics.pickFocusForecast(sessionForecast, weeklyForecast)
                }
            }

            val ringBitmaps = remember(snapshot, style) {
                if (style.gaugeVisual == WidgetGaugeVisual.CIRCULAR_RINGS ||
                    style.gaugeVisual == WidgetGaugeVisual.RING_FORECAST_SPLIT
                ) {
                    prepareRingBitmaps(appContext, snapshot, style)
                } else null
            }

            val sparkBitmap = remember(activeForecast, style) {
                if (style.gaugeVisual == WidgetGaugeVisual.SPARKLINE_CARD && activeForecast != null) {
                    val lineArgb = resolveRiskColorArgb(appContext, activeForecast.riskLevel, style.themeStyle)
                    val guideArgb = resolveTrackArgb(appContext, style)
                    WidgetBitmapRenderer.renderSparkline(
                        forecast = activeForecast,
                        lineColorArgb = lineArgb,
                        guideColorArgb = guideArgb,
                        widthPx = 460,
                        heightPx = 128
                    )
                } else null
            }

            val dailyBarsBitmap = remember(snapshot, weeklyForecast, style, now) {
                if (style.gaugeVisual == WidgetGaugeVisual.DAILY_BURN_BARS) {
                    prepareDailyBarsBitmap(appContext, snapshot, weeklyForecast, style, now)
                } else null
            }

            val paceGaugeBitmap = remember(activeForecast, style) {
                if (style.gaugeVisual == WidgetGaugeVisual.PACE_SPEEDOMETER) {
                    preparePaceGaugeBitmap(appContext, activeForecast, style)
                } else null
            }

            val segmentedBitmaps = remember(snapshot, style) {
                if (style.gaugeVisual == WidgetGaugeVisual.SEGMENTED_BATTERY) {
                    val track = resolveTrackArgb(appContext, style)
                    val sColor = resolveAccentColorArgb(appContext, snapshot.sessionLevel, style.accentPalette, WindowKind.SESSION, style.themeStyle)
                    val wColor = resolveAccentColorArgb(appContext, snapshot.weeklyLevel, style.accentPalette, WindowKind.WEEKLY, style.themeStyle)
                    val sBmp = WidgetBitmapRenderer.renderSegmentedBar(
                        fraction = style.progressFraction(snapshot.sessionRemainingPercent),
                        fillColorArgb = sColor,
                        trackColorArgb = track
                    )
                    val wBmp = WidgetBitmapRenderer.renderSegmentedBar(
                        fraction = style.progressFraction(snapshot.weeklyRemainingPercent),
                        fillColorArgb = wColor,
                        trackColorArgb = track
                    )
                    sBmp to wBmp
                } else null
            }

            val heatStripBitmap = remember(snapshot, weeklyForecast, style, now) {
                if (style.gaugeVisual == WidgetGaugeVisual.WEEKLY_HEAT_STRIP) {
                    val buckets = computeSevenDayBuckets(snapshot, now)
                    val budget = weeklyForecast?.dailyBudgetPerDay ?: (100.0 / 7.0)
                    WidgetBitmapRenderer.renderWeeklyHeatStrip(
                        buckets = buckets,
                        dailyBudgetPercent = budget,
                        activeColorArgb = resolveAccentColorArgb(appContext, QuotaLevel.HIGH, style.accentPalette, WindowKind.WEEKLY, style.themeStyle),
                        overBudgetColorArgb = resolveRiskColorArgb(appContext, RiskLevel.HIGH, style.themeStyle),
                        trackColorArgb = resolveTrackArgb(appContext, style),
                        labelColorArgb = resolveSecondaryTextArgb(appContext, style),
                        todayLabelColorArgb = resolvePrimaryTextArgb(appContext, style)
                    )
                } else null
            }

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
                    segmentedBitmaps = segmentedBitmaps,
                    heatStripBitmap = heatStripBitmap,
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
    segmentedBitmaps: Pair<Bitmap, Bitmap>?,
    heatStripBitmap: Bitmap?,
    nowMillis: Long
) {
    val size = LocalSize.current
    val isWide = size.width >= 200.dp
    val isTall = size.height >= 95.dp
    val isLarge = size.height >= 160.dp

    // 1. Minimalist Transparent Wallpaper Text Strip
    if (style.gaugeVisual == WidgetGaugeVisual.MINIMAL_TEXT_STRIP) {
        StyledWidgetContainer(
            style = style,
            horizontalPadDp = 8,
            verticalPadDp = 4,
            transparentBackground = true
        ) {
            if (snapshot.status == SyncStatus.SIGN_IN_REQUIRED) {
                SignInRequiredContent(detailed = isWide, style = style)
            } else {
                val sText = "S ${style.formatPercentValue(snapshot.sessionRemainingPercent, false)}"
                val wText = "W ${style.formatPercentValue(snapshot.weeklyRemainingPercent, false)}"
                val resetPart = if (style.showResetTimers && snapshot.sessionResetCountdown.isNotBlank()) {
                    " · ${compactResetLabel(snapshot.sessionResetCountdown, prefixWithIn = true)}"
                } else ""
                val stripText = when (style.windowFilter) {
                    WidgetWindowFilter.SESSION_ONLY -> "$sText$resetPart"
                    WidgetWindowFilter.WEEKLY_ONLY -> "$wText${if (style.showResetTimers && snapshot.weeklyResetCountdown.isNotBlank()) " · ${compactResetLabel(snapshot.weeklyResetCountdown, true)}" else ""}"
                    else -> "$sText · $wText$resetPart"
                }
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stripText,
                        maxLines = 1,
                        style = TextStyle(
                            color = quotaColorProvider(snapshot.sessionLevel, style.accentPalette, WindowKind.SESSION),
                            fontSize = style.scaledSp(if (isWide) 15 else 13).sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    )
                    if (style.showRefreshButton) {
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        RefreshIconButton(iconSizeDp = 13, tint = secondaryTextColor(style))
                    }
                }
            }
        }
        return
    }

    // 2. Hero Countdown Desk Card
    if (style.gaugeVisual == WidgetGaugeVisual.HERO_COUNTDOWN) {
        val showWeeklyHero = style.windowFilter == WidgetWindowFilter.WEEKLY_ONLY
        val heroPct = if (showWeeklyHero) snapshot.weeklyRemainingPercent else snapshot.sessionRemainingPercent
        val heroLevel = if (showWeeklyHero) snapshot.weeklyLevel else snapshot.sessionLevel
        val heroKind = if (showWeeklyHero) WindowKind.WEEKLY else WindowKind.SESSION
        val heroReset = if (showWeeklyHero) snapshot.weeklyResetCountdown else snapshot.sessionResetCountdown
        val subText = if (showWeeklyHero) {
            "Session ${style.formatPercentValue(snapshot.sessionRemainingPercent, false)}"
        } else {
            "Weekly ${style.formatPercentValue(snapshot.weeklyRemainingPercent, false)}"
        }

        StyledWidgetContainer(style = style, horizontalPadDp = 14, verticalPadDp = 10) {
            if (snapshot.status == SyncStatus.SIGN_IN_REQUIRED) {
                SignInRequiredContent(detailed = isWide, style = style)
            } else {
                Column(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    WidgetHeaderRow(
                        title = if (showWeeklyHero) "Weekly Quota" else "Session Quota",
                        updatedText = snapshot.formattedLastUpdated(nowMillis),
                        showUpdated = isWide,
                        iconSizeDp = 14,
                        style = style
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = style.formatPercentValue(heroPct, includeWord = false),
                        style = TextStyle(
                            color = quotaColorProvider(heroLevel, style.accentPalette, heroKind),
                            fontSize = style.scaledSp(if (isTall) 32 else 24).sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    )
                    if (style.showResetTimers) {
                        Text(
                            text = if (heroReset.isBlank()) "Tap to sync" else compactResetLabel(heroReset, prefixWithIn = true),
                            maxLines = 1,
                            style = TextStyle(
                                color = primaryTextColor(style),
                                fontSize = style.scaledSp(if (isTall) 13 else 11).sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                    if (style.windowFilter != WidgetWindowFilter.SESSION_ONLY &&
                        style.windowFilter != WidgetWindowFilter.WEEKLY_ONLY
                    ) {
                        Spacer(modifier = GlanceModifier.height(2.dp))
                        Text(
                            text = subText,
                            maxLines = 1,
                            style = TextStyle(
                                color = secondaryTextColor(style),
                                fontSize = style.scaledSp(10).sp
                            )
                        )
                    }
                }
            }
        }
        return
    }

    // 3. Ring + Forecast Split Card
    if (style.gaugeVisual == WidgetGaugeVisual.RING_FORECAST_SPLIT && ringBitmaps != null) {
        StyledWidgetContainer(style = style, horizontalPadDp = 12, verticalPadDp = 10) {
            if (snapshot.status == SyncStatus.SIGN_IN_REQUIRED) {
                SignInRequiredContent(detailed = isWide, style = style)
            } else {
                Column(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    WidgetHeaderRow(
                        title = "Gemini Pace",
                        updatedText = snapshot.formattedLastUpdated(nowMillis),
                        showUpdated = isWide,
                        iconSizeDp = 14,
                        style = style
                    )
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            provider = ImageProvider(ringBitmaps.concentricDual),
                            contentDescription = "Session and weekly rings",
                            modifier = GlanceModifier.size(if (isTall) 66.dp else 46.dp)
                        )
                        Spacer(modifier = GlanceModifier.width(10.dp))
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            Text(
                                text = "S ${style.formatPercentValue(snapshot.sessionRemainingPercent, false)} · W ${style.formatPercentValue(snapshot.weeklyRemainingPercent, false)}",
                                maxLines = 1,
                                style = TextStyle(
                                    color = primaryTextColor(style),
                                    fontSize = style.scaledSp(13).sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            if (focusForecast != null) {
                                val rst = if (focusForecast.kind == WindowKind.WEEKLY) {
                                    snapshot.weeklyResetCountdown
                                } else snapshot.sessionResetCountdown
                                Text(
                                    text = UsageAnalytics.formatEtaHeadline(focusForecast, rst, nowMillis),
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = riskColorProvider(focusForecast.riskLevel),
                                        fontSize = style.scaledSp(11).sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                                val rateLine = if (focusForecast.isDailyWindow) {
                                    "Pace ${UsageAnalytics.formatDailyRate(focusForecast.burnRatePerDay)}"
                                } else {
                                    "Burn ${UsageAnalytics.formatHourlyRate(focusForecast.burnRatePerHour)}"
                                }
                                Text(
                                    text = rateLine,
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = secondaryTextColor(style),
                                        fontSize = style.scaledSp(10).sp
                                    )
                                )
                            } else if (style.showResetTimers) {
                                Text(
                                    text = compactResetLabel(snapshot.sessionResetCountdown, prefixWithIn = true),
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = secondaryTextColor(style),
                                        fontSize = style.scaledSp(10).sp
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    // 4. Weekly 7-Day Heat Strip
    if (style.gaugeVisual == WidgetGaugeVisual.WEEKLY_HEAT_STRIP && heatStripBitmap != null) {
        StyledWidgetContainer(style = style, horizontalPadDp = 12, verticalPadDp = 10) {
            if (snapshot.status == SyncStatus.SIGN_IN_REQUIRED) {
                SignInRequiredContent(detailed = isWide, style = style)
            } else {
                Column(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    WidgetHeaderRow(
                        title = "7-Day Heat",
                        updatedText = "W ${style.formatPercentValue(snapshot.weeklyRemainingPercent, false)}",
                        showUpdated = true,
                        iconSizeDp = 14,
                        style = style
                    )
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    Image(
                        provider = ImageProvider(heatStripBitmap),
                        contentDescription = "7-day usage heat strip",
                        contentScale = ContentScale.FillBounds,
                        modifier = GlanceModifier.fillMaxWidth().height(if (isTall) 58.dp else 40.dp)
                    )
                    if (style.showResetTimers && isTall) {
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        Text(
                            text = "S ${style.formatPercentValue(snapshot.sessionRemainingPercent, false)} · ${compactResetLabel(snapshot.weeklyResetCountdown, true)}",
                            maxLines = 1,
                            style = TextStyle(
                                color = secondaryTextColor(style),
                                fontSize = style.scaledSp(10).sp
                            )
                        )
                    }
                }
            }
        }
        return
    }

    // 5. Segmented LED / Battery Meters
    if (style.gaugeVisual == WidgetGaugeVisual.SEGMENTED_BATTERY && segmentedBitmaps != null) {
        val (sBmp, wBmp) = segmentedBitmaps
        StyledWidgetContainer(style = style, horizontalPadDp = 12, verticalPadDp = 8) {
            if (snapshot.status == SyncStatus.SIGN_IN_REQUIRED) {
                SignInRequiredContent(detailed = isWide, style = style)
            } else {
                Column(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    WidgetHeaderRow(
                        title = "Gemini LED",
                        updatedText = snapshot.formattedLastUpdated(nowMillis),
                        showUpdated = isWide,
                        iconSizeDp = 14,
                        style = style
                    )
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    if (style.windowFilter != WidgetWindowFilter.WEEKLY_ONLY) {
                        SegmentedMeterRow(
                            label = "Session",
                            valueText = style.formatPercentValue(snapshot.sessionRemainingPercent, false),
                            valueColor = quotaColorProvider(snapshot.sessionLevel, style.accentPalette, WindowKind.SESSION),
                            bitmap = sBmp,
                            resetText = snapshot.sessionResetCountdown,
                            showReset = isTall && style.showResetTimers,
                            style = style
                        )
                    }
                    if (style.windowFilter != WidgetWindowFilter.SESSION_ONLY &&
                        style.windowFilter != WidgetWindowFilter.WEEKLY_ONLY
                    ) {
                        Spacer(modifier = GlanceModifier.height(6.dp))
                    }
                    if (style.windowFilter != WidgetWindowFilter.SESSION_ONLY) {
                        SegmentedMeterRow(
                            label = "Weekly",
                            valueText = style.formatPercentValue(snapshot.weeklyRemainingPercent, false),
                            valueColor = quotaColorProvider(snapshot.weeklyLevel, style.accentPalette, WindowKind.WEEKLY),
                            bitmap = wBmp,
                            resetText = snapshot.weeklyResetCountdown,
                            showReset = isTall && style.showResetTimers,
                            style = style
                        )
                    }
                }
            }
        }
        return
    }

    // Delegate existing specialized gauge styles cleanly
    if (style.gaugeVisual == WidgetGaugeVisual.CIRCULAR_RINGS && ringBitmaps != null &&
        style.windowFilter == WidgetWindowFilter.BOTH_HORIZONTAL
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
                        if (style.gaugeVisual == WidgetGaugeVisual.CIRCULAR_RINGS && ringBitmaps != null) {
                            InnerTileCard(style = style, padHorizontalDp = 8, padVerticalDp = 5, modifier = GlanceModifier.fillMaxWidth()) {
                                RingTileContent(
                                    label = "Session",
                                    ringBitmap = ringBitmaps.sessionRing,
                                    ringSizeDp = if (isLarge) 48 else 36,
                                    resetText = snapshot.sessionResetCountdown,
                                    showReset = style.showResetTimers,
                                    horizontalCompact = true,
                                    style = style
                                )
                            }
                            Spacer(modifier = GlanceModifier.height(5.dp))
                            InnerTileCard(style = style, padHorizontalDp = 8, padVerticalDp = 5, modifier = GlanceModifier.fillMaxWidth()) {
                                RingTileContent(
                                    label = "Weekly",
                                    ringBitmap = ringBitmaps.weeklyRing,
                                    ringSizeDp = if (isLarge) 48 else 36,
                                    resetText = snapshot.weeklyResetCountdown,
                                    showReset = style.showResetTimers,
                                    horizontalCompact = true,
                                    style = style
                                )
                            }
                        } else {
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

@Composable
private fun SegmentedMeterRow(
    label: String,
    valueText: String,
    valueColor: androidx.glance.unit.ColorProvider,
    bitmap: Bitmap,
    resetText: String,
    showReset: Boolean,
    style: WidgetStyleConfig
) {
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1,
                style = TextStyle(
                    color = secondaryTextColor(style),
                    fontSize = style.scaledSp(11).sp,
                    fontWeight = FontWeight.Medium
                )
            )
            Text(
                text = valueText,
                maxLines = 1,
                style = TextStyle(
                    color = valueColor,
                    fontSize = style.scaledSp(13).sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
        Spacer(modifier = GlanceModifier.height(3.dp))
        Image(
            provider = ImageProvider(bitmap),
            contentDescription = "$label meter",
            contentScale = ContentScale.FillBounds,
            modifier = GlanceModifier.fillMaxWidth().height(11.dp)
        )
        if (showReset && resetText.isNotBlank()) {
            Spacer(modifier = GlanceModifier.height(2.dp))
            Text(
                text = compactResetLabel(resetText, prefixWithIn = true),
                maxLines = 1,
                style = TextStyle(
                    color = secondaryTextColor(style),
                    fontSize = style.scaledSp(10).sp
                )
            )
        }
    }
}
