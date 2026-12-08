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
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.local.geminiusage.data.QuotaLevel
import com.local.geminiusage.data.RiskLevel
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageAnalytics
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSample
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.data.WidgetConfigRepository
import com.local.geminiusage.data.WidgetStyleConfig
import com.local.geminiusage.data.WindowForecast
import com.local.geminiusage.data.WindowKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Variant 10: 7-Day Daily Burn Bar Chart Widget.
 *
 * Plots 7 vertical daily usage columns (last 7 calendar days ending Today) against a horizontal
 * dashed Safe Daily Budget line (~14.3%/day or dynamic remaining allowance), with horizontal
 * Session & Weekly summary chips on top.
 */
class DailyBurnBarsWidget : GlanceAppWidget() {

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
            val (_, weeklyForecast) = remember(snapshot, now) { computeForecasts(snapshot, now) }
            val chartBitmap = remember(snapshot, weeklyForecast, style, now) {
                prepareDailyBarsBitmap(appContext, snapshot, weeklyForecast, style, now)
            }
            GlanceTheme {
                DailyBurnBarsBody(
                    snapshot = snapshot,
                    style = style,
                    weeklyForecast = weeklyForecast,
                    barsBitmap = chartBitmap,
                    nowMillis = now
                )
            }
        }
    }
}

class DailyBurnBarsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DailyBurnBarsWidget()
}

internal fun prepareDailyBarsBitmap(
    context: Context,
    snapshot: UsageSnapshot,
    weeklyForecast: WindowForecast?,
    style: WidgetStyleConfig,
    nowMillis: Long
): Bitmap {
    val buckets = computeSevenDayBuckets(snapshot, nowMillis)
    val budget = weeklyForecast?.dailyBudgetPerDay ?: (100.0 / 7.0)

    val safeColor = resolveAccentColorArgb(
        context,
        QuotaLevel.HIGH,
        style.accentPalette,
        WindowKind.WEEKLY,
        style.themeStyle
    )
    val warnColor = resolveRiskColorArgb(context, RiskLevel.MODERATE, style.themeStyle)
    val overColor = resolveRiskColorArgb(context, RiskLevel.HIGH, style.themeStyle)
    val track = resolveTrackArgb(context, style)
    val muted = resolveSecondaryTextArgb(context, style)
    val primary = resolvePrimaryTextArgb(context, style)

    return WidgetBitmapRenderer.renderDailyBurnBars(
        buckets = buckets,
        dailyBudgetPercent = budget,
        safeBarColorArgb = safeColor,
        warnBarColorArgb = warnColor,
        overBarColorArgb = overColor,
        trackColorArgb = track,
        labelColorArgb = muted,
        todayLabelColorArgb = primary,
        widthPx = 460,
        heightPx = 152
    )
}

/**
 * Computes positive usage deltas accrued within each of the last 7 local calendar days.
 * Safely ignores negative drops caused by weekly quota resets.
 */
internal fun computeSevenDayBuckets(
    snapshot: UsageSnapshot,
    nowMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault()
): List<WidgetBitmapRenderer.DailyBarBucket> {
    val today: LocalDate = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
    val dates = (6 downTo 0).map { offset -> today.minusDays(offset.toLong()) }
    val dayIndexByDate = dates.withIndex().associate { it.value to it.index }
    val totals = DoubleArray(7)

    val currentUsed = snapshot.weeklyRemainingPercent?.let { (100 - it).coerceIn(0, 100).toDouble() }
    val samples = buildList {
        addAll(snapshot.weeklyHistory.filter { it.recordedAtMillis <= nowMillis })
        if (currentUsed != null) {
            val last = lastOrNull()
            if (last == null || nowMillis - last.recordedAtMillis > 5_000L || last.usedPercent != currentUsed) {
                add(UsageSample(nowMillis, currentUsed, snapshot.weeklyResetsAtMillis))
            }
        }
    }

    if (samples.size >= 2) {
        for (i in 0 until samples.size - 1) {
            val a = samples[i]
            val b = samples[i + 1]
            if (b.recordedAtMillis <= a.recordedAtMillis) continue

            val sameCycle = if (a.resetsAtMillis != null && b.resetsAtMillis != null) {
                abs(b.resetsAtMillis - a.resetsAtMillis) <= 600_000L
            } else {
                (b.usedPercent - a.usedPercent) >= -4.0
            }

            if (!sameCycle) {
                // Quota reset between a and b: attribute b.usedPercent to b's calendar day
                val bDate = Instant.ofEpochMilli(b.recordedAtMillis).atZone(zoneId).toLocalDate()
                dayIndexByDate[bDate]?.let { idx -> totals[idx] += max(0.0, b.usedPercent) }
                continue
            }

            val delta = max(0.0, b.usedPercent - a.usedPercent)
            if (delta <= 0.01) continue

            val startDate = Instant.ofEpochMilli(a.recordedAtMillis).atZone(zoneId).toLocalDate()
            val endDate = Instant.ofEpochMilli(b.recordedAtMillis).atZone(zoneId).toLocalDate()
            if (startDate == endDate) {
                dayIndexByDate[endDate]?.let { idx -> totals[idx] += delta }
            } else {
                // Distribute proportionally across spanned days
                val totalMs = (b.recordedAtMillis - a.recordedAtMillis).toDouble()
                var cursorDate = startDate
                while (!cursorDate.isAfter(endDate)) {
                    val dayStartMs = cursorDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
                    val dayEndMs = cursorDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
                    val segStart = max(a.recordedAtMillis, dayStartMs)
                    val segEnd = kotlin.math.min(b.recordedAtMillis, dayEndMs)
                    if (segEnd > segStart) {
                        val share = (segEnd - segStart) / totalMs
                        dayIndexByDate[cursorDate]?.let { idx -> totals[idx] += delta * share }
                    }
                    cursorDate = cursorDate.plusDays(1)
                }
            }
        }
    } else if (samples.size == 1 && currentUsed != null && currentUsed > 0.0) {
        // First reading ever: attribute observed usage so far to today (or evenly across elapsed cycle days)
        val hoursLeft = snapshot.weeklyResetsAtMillis
            ?.let { (it - nowMillis) / 3_600_000.0 }
            ?.takeIf { it in 0.0..168.0 }
        val elapsedDays = hoursLeft?.let { ((168.0 - it) / 24.0).coerceAtLeast(1.0) } ?: 1.0
        if (elapsedDays <= 1.2) {
            totals[6] = currentUsed
        } else {
            val wholeDays = elapsedDays.toInt().coerceIn(1, 7)
            val perDay = currentUsed / wholeDays
            for (i in (7 - wholeDays) until 7) {
                totals[i] = perDay
            }
        }
    }

    return dates.mapIndexed { idx, date ->
        val shortDay = date.dayOfWeek
            .getDisplayName(JavaTextStyle.SHORT, Locale.getDefault())
            .take(3)
        WidgetBitmapRenderer.DailyBarBucket(
            dayShortLabel = shortDay,
            usedPercent = totals[idx].coerceIn(0.0, 100.0),
            isToday = idx == 6
        )
    }
}

@Composable
internal fun DailyBurnBarsBody(
    snapshot: UsageSnapshot,
    style: WidgetStyleConfig,
    weeklyForecast: WindowForecast?,
    barsBitmap: Bitmap,
    nowMillis: Long
) {
    val size = LocalSize.current
    val isWide = size.width >= 200.dp
    val isTall = size.height >= 95.dp
    val isLarge = size.height >= 160.dp

    val budgetStr = UsageAnalytics.formatDailyRate(weeklyForecast?.dailyBudgetPerDay ?: (100.0 / 7.0))

    StyledWidgetContainer(
        style = style,
        horizontalPadDp = if (isWide) 13 else 10,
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
                    title = if (isWide) "7-Day Daily Burn · Budget $budgetStr" else "7-Day Burn",
                    updatedText = snapshot.formattedLastUpdated(nowMillis),
                    showUpdated = isWide,
                    iconSizeDp = 14,
                    style = style
                )

                Spacer(modifier = GlanceModifier.height(4.dp))

                // Horizontal Session | Weekly pills
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InnerTileCard(
                        style = style,
                        padHorizontalDp = 8,
                        padVerticalDp = 4,
                        modifier = GlanceModifier.defaultWeight()
                    ) {
                        Row(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isWide) "Session" else "S",
                                modifier = GlanceModifier.defaultWeight(),
                                maxLines = 1,
                                style = TextStyle(color = secondaryTextColor(style), fontSize = 10.sp)
                            )
                            Text(
                                text = style.formatPercentValue(snapshot.sessionRemainingPercent, false),
                                maxLines = 1,
                                style = TextStyle(
                                    color = quotaColorProvider(snapshot.sessionLevel, style.accentPalette, WindowKind.SESSION),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                    Spacer(modifier = GlanceModifier.width(8.dp))
                    InnerTileCard(
                        style = style,
                        padHorizontalDp = 8,
                        padVerticalDp = 4,
                        modifier = GlanceModifier.defaultWeight()
                    ) {
                        Row(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isWide) "Weekly" else "W",
                                modifier = GlanceModifier.defaultWeight(),
                                maxLines = 1,
                                style = TextStyle(color = secondaryTextColor(style), fontSize = 10.sp)
                            )
                            Text(
                                text = style.formatPercentValue(snapshot.weeklyRemainingPercent, false),
                                maxLines = 1,
                                style = TextStyle(
                                    color = quotaColorProvider(snapshot.weeklyLevel, style.accentPalette, WindowKind.WEEKLY),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }

                if (isTall) {
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    Image(
                        provider = ImageProvider(barsBitmap),
                        contentDescription = "7-day daily usage bar chart with safe daily budget line",
                        contentScale = ContentScale.FillBounds,
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .height(if (isLarge) 82.dp else 56.dp)
                    )
                }

                if (isLarge && weeklyForecast != null && style.showForecastFooter) {
                    Spacer(modifier = GlanceModifier.height(5.dp))
                    ForecastFooterBlock(
                        forecast = weeklyForecast,
                        resetText = snapshot.weeklyResetCountdown,
                        nowMillis = nowMillis,
                        compact = true,
                        style = style
                    )
                }
            }
        }
    }
}
