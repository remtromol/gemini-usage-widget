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
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.local.geminiusage.data.RiskLevel
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageAnalytics
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.data.WidgetConfigRepository
import com.local.geminiusage.data.WidgetStyleConfig
import com.local.geminiusage.data.WindowForecast
import com.local.geminiusage.data.WindowKind
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Variant 11: Pace-ometer ("Ahead / Behind Safe Pace" Speedometer Gauge).
 *
 * Shows a semicircular speedometer needle indicating whether your current consumption is ahead of
 * safe linear pace (right = green buffer) or burning faster than linear pace (left = red over-pace),
 * paired with horizontal Session & Weekly readout cards.
 */
class PaceGaugeWidget : GlanceAppWidget() {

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
            val (sessionForecast, weeklyForecast) = remember(snapshot, now) { computeForecasts(snapshot, now) }
            val focus = remember(sessionForecast, weeklyForecast) {
                UsageAnalytics.pickFocusForecast(sessionForecast, weeklyForecast)
            }
            val gaugeBitmap = remember(focus, style) { preparePaceGaugeBitmap(appContext, focus, style) }
            GlanceTheme {
                PaceGaugeWidgetBody(
                    snapshot = snapshot,
                    style = style,
                    focusForecast = focus,
                    gaugeBitmap = gaugeBitmap,
                    nowMillis = now
                )
            }
        }
    }
}

class PaceGaugeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PaceGaugeWidget()
}

internal fun preparePaceGaugeBitmap(
    context: Context,
    focusForecast: WindowForecast?,
    style: WidgetStyleConfig
): Bitmap {
    // Derive paceDelta directly, or fall back to (projectedRemaining - 25) heuristic when reset timer isn't parsed yet
    val delta = focusForecast?.paceDelta
        ?: focusForecast?.let { (it.projectedRemainingClamped - 35.0) * 0.5 }

    val rounded = delta?.roundToInt() ?: 0
    val headline = when {
        focusForecast == null -> "--"
        rounded >= 2 -> "+${rounded}%"
        rounded <= -2 -> "-${abs(rounded)}%"
        else -> "On Pace"
    }
    val sub = when {
        focusForecast == null -> "Sync to measure"
        rounded >= 2 -> "Safe Buffer"
        rounded <= -2 -> "Over Pace"
        else -> "Balanced"
    }

    val safeArgb = resolveRiskColorArgb(context, RiskLevel.LOW, style.themeStyle)
    val warnArgb = resolveRiskColorArgb(context, RiskLevel.MODERATE, style.themeStyle)
    val dangerArgb = resolveRiskColorArgb(context, RiskLevel.HIGH, style.themeStyle)
    val needleArgb = resolvePrimaryTextArgb(context, style)
    val trackArgb = resolveTrackArgb(context, style)
    val subArgb = resolveSecondaryTextArgb(context, style)

    return WidgetBitmapRenderer.renderPaceSpeedometer(
        paceDeltaPercent = delta,
        headlineValue = headline,
        subLabel = sub,
        safeColorArgb = safeArgb,
        warnColorArgb = warnArgb,
        dangerColorArgb = dangerArgb,
        needleColorArgb = needleArgb,
        trackColorArgb = trackArgb,
        subTextColorArgb = subArgb,
        widthPx = 320,
        heightPx = 185
    )
}

@Composable
internal fun PaceGaugeWidgetBody(
    snapshot: UsageSnapshot,
    style: WidgetStyleConfig,
    focusForecast: WindowForecast?,
    gaugeBitmap: Bitmap,
    nowMillis: Long
) {
    val size = LocalSize.current
    val isWide = size.width >= 200.dp
    val isTall = size.height >= 95.dp

    val windowLabel = if (focusForecast?.kind == WindowKind.WEEKLY) "Weekly Pace" else "Session Pace"

    StyledWidgetContainer(
        style = style,
        horizontalPadDp = if (isWide) 13 else 10,
        verticalPadDp = if (isTall) 10 else 7
    ) {
        if (snapshot.status == SyncStatus.SIGN_IN_REQUIRED) {
            SignInRequiredContent(detailed = isWide, style = style)
        } else if (isWide) {
            // Wide 4x1 or 4x2: Speedometer on Left | Stacked or Horizontal Session + Weekly details on Right
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WidgetHeaderRow(
                    title = "Gemini · $windowLabel",
                    updatedText = snapshot.formattedLastUpdated(nowMillis),
                    showUpdated = true,
                    iconSizeDp = 14,
                    style = style
                )
                Spacer(modifier = GlanceModifier.height(if (isTall) 6.dp else 3.dp))
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InnerTileCard(
                        style = style,
                        padHorizontalDp = 6,
                        padVerticalDp = 4
                    ) {
                        Image(
                            provider = ImageProvider(gaugeBitmap),
                            contentDescription = "Pace speedometer gauge",
                            modifier = GlanceModifier
                                .width(if (isTall) 118.dp else 88.dp)
                                .height(if (isTall) 68.dp else 48.dp)
                        )
                    }
                    Spacer(modifier = GlanceModifier.width(10.dp))
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        if (isTall) {
                            HorizontalDualTilesRow(
                                snapshot = snapshot,
                                style = style,
                                valueFontSp = 13,
                                barHeightDp = 5,
                                showReset = true,
                                showWordSuffix = false
                            )
                        } else {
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
                    }
                }
            }
        } else {
            // Compact 2x2 or 2x1: Centered speedometer with S / W bottom row
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isTall) {
                    WidgetHeaderRow(
                        title = "Pace",
                        updatedText = "",
                        showUpdated = false,
                        iconSizeDp = 13,
                        style = style
                    )
                    Image(
                        provider = ImageProvider(gaugeBitmap),
                        contentDescription = "Pace speedometer",
                        modifier = GlanceModifier.width(114.dp).height(64.dp)
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "S ${style.formatPercentValue(snapshot.sessionRemainingPercent, false)}",
                            modifier = GlanceModifier.defaultWeight(),
                            maxLines = 1,
                            style = TextStyle(
                                color = quotaColorProvider(snapshot.sessionLevel, style.accentPalette, WindowKind.SESSION),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = "W ${style.formatPercentValue(snapshot.weeklyRemainingPercent, false)}",
                            maxLines = 1,
                            style = TextStyle(
                                color = quotaColorProvider(snapshot.weeklyLevel, style.accentPalette, WindowKind.WEEKLY),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                } else {
                    Row(
                        modifier = GlanceModifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            provider = ImageProvider(gaugeBitmap),
                            contentDescription = "Pace speedometer",
                            modifier = GlanceModifier.width(74.dp).height(44.dp)
                        )
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            Text(
                                text = "S ${style.formatPercentValue(snapshot.sessionRemainingPercent, false)}",
                                maxLines = 1,
                                style = TextStyle(
                                    color = quotaColorProvider(snapshot.sessionLevel, style.accentPalette, WindowKind.SESSION),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = "W ${style.formatPercentValue(snapshot.weeklyRemainingPercent, false)}",
                                maxLines = 1,
                                style = TextStyle(
                                    color = quotaColorProvider(snapshot.weeklyLevel, style.accentPalette, WindowKind.WEEKLY),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
