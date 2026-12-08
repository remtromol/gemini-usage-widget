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
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.local.geminiusage.data.QuotaDisplayMode
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.data.WidgetConfigRepository
import com.local.geminiusage.data.WidgetStyleConfig
import com.local.geminiusage.data.WindowKind

/**
 * Variant 6: Dual Circular Ring Gauges (Session | Weekly side-by-side rings,
 * morphing into concentric dual rings on ultra-compact 2x1 cells).
 */
class RingGaugeWidget : GlanceAppWidget() {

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
            val bitmaps = remember(snapshot, style) { prepareRingBitmaps(appContext, snapshot, style) }
            GlanceTheme {
                RingGaugeWidgetBody(
                    snapshot = snapshot,
                    style = style,
                    bitmaps = bitmaps
                )
            }
        }
    }
}

class RingGaugeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RingGaugeWidget()
}

internal data class RingBitmaps(
    val sessionRing: Bitmap,
    val weeklyRing: Bitmap,
    val concentricDual: Bitmap
)

internal fun prepareRingBitmaps(
    context: Context,
    snapshot: UsageSnapshot,
    style: WidgetStyleConfig
): RingBitmaps {
    val sColor = resolveAccentColorArgb(
        context,
        snapshot.sessionLevel,
        style.accentPalette,
        WindowKind.SESSION,
        style.themeStyle
    )
    val wColor = resolveAccentColorArgb(
        context,
        snapshot.weeklyLevel,
        style.accentPalette,
        WindowKind.WEEKLY,
        style.themeStyle
    )
    val track = resolveTrackArgb(context, style)
    val subColor = resolveSecondaryTextArgb(context, style)
    val word = if (style.displayMode == QuotaDisplayMode.USED) "used" else "left"

    val sRing = WidgetBitmapRenderer.renderCircularRing(
        progressFraction = style.progressFraction(snapshot.sessionRemainingPercent),
        centerText = style.formatPercentValue(snapshot.sessionRemainingPercent, includeWord = false),
        subText = if (snapshot.sessionRemainingPercent != null) word else null,
        ringColorArgb = sColor,
        trackColorArgb = track,
        textColorArgb = sColor,
        subTextColorArgb = subColor,
        sizePx = 180
    )

    val wRing = WidgetBitmapRenderer.renderCircularRing(
        progressFraction = style.progressFraction(snapshot.weeklyRemainingPercent),
        centerText = style.formatPercentValue(snapshot.weeklyRemainingPercent, includeWord = false),
        subText = if (snapshot.weeklyRemainingPercent != null) word else null,
        ringColorArgb = wColor,
        trackColorArgb = track,
        textColorArgb = wColor,
        subTextColorArgb = subColor,
        sizePx = 180
    )

    val concentric = WidgetBitmapRenderer.renderConcentricDualRings(
        outerFraction = style.progressFraction(snapshot.sessionRemainingPercent),
        innerFraction = style.progressFraction(snapshot.weeklyRemainingPercent),
        outerColorArgb = sColor,
        innerColorArgb = wColor,
        trackColorArgb = track,
        sizePx = 144
    )

    return RingBitmaps(sRing, wRing, concentric)
}

@Composable
internal fun RingGaugeWidgetBody(
    snapshot: UsageSnapshot,
    style: WidgetStyleConfig,
    bitmaps: RingBitmaps
) {
    val size = LocalSize.current
    val isWide = size.width >= 200.dp
    val isTall = size.height >= 95.dp
    val muted = secondaryTextColor(style)

    StyledWidgetContainer(
        style = style,
        horizontalPadDp = if (isWide) 12 else 9,
        verticalPadDp = if (isTall) 10 else 7
    ) {
        if (snapshot.status == SyncStatus.SIGN_IN_REQUIRED) {
            SignInRequiredContent(detailed = isWide, style = style)
        } else if (!isWide && !isTall) {
            // ~2x1: Concentric Dual Rings (Outer = Session, Inner = Weekly) + compact text
            Row(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    provider = ImageProvider(bitmaps.concentricDual),
                    contentDescription = "Session and Weekly concentric rings",
                    modifier = GlanceModifier.size(44.dp)
                )
                Spacer(modifier = GlanceModifier.width(8.dp))
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = "S ${style.formatPercentValue(snapshot.sessionRemainingPercent, false)}",
                        maxLines = 1,
                        style = TextStyle(
                            color = quotaColorProvider(snapshot.sessionLevel, style.accentPalette, WindowKind.SESSION),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "W ${style.formatPercentValue(snapshot.weeklyRemainingPercent, false)}",
                        maxLines = 1,
                        style = TextStyle(
                            color = quotaColorProvider(snapshot.weeklyLevel, style.accentPalette, WindowKind.WEEKLY),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
                RefreshIconButton(iconSizeDp = 13, tint = muted)
            }
        } else {
            val ringDp = when {
                isWide && isTall -> 66
                isTall -> 52
                else -> 44
            }

            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WidgetHeaderRow(
                    title = if (isWide) "Gemini Rings" else "Gemini",
                    updatedText = snapshot.formattedLastUpdated(),
                    showUpdated = isWide,
                    iconSizeDp = 14,
                    style = style
                )
                Spacer(modifier = GlanceModifier.height(if (isTall) 6.dp else 3.dp))

                // Always align Session | Weekly horizontally
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InnerTileCard(
                        style = style,
                        padHorizontalDp = 6,
                        padVerticalDp = if (isTall) 7 else 4,
                        modifier = GlanceModifier.defaultWeight()
                    ) {
                        RingTileContent(
                            label = "Session",
                            ringBitmap = bitmaps.sessionRing,
                            ringSizeDp = ringDp,
                            resetText = snapshot.sessionResetCountdown,
                            showReset = isTall && style.showResetTimers,
                            horizontalCompact = isWide && !isTall,
                            style = style
                        )
                    }
                    Spacer(modifier = GlanceModifier.width(8.dp))
                    InnerTileCard(
                        style = style,
                        padHorizontalDp = 6,
                        padVerticalDp = if (isTall) 7 else 4,
                        modifier = GlanceModifier.defaultWeight()
                    ) {
                        RingTileContent(
                            label = "Weekly",
                            ringBitmap = bitmaps.weeklyRing,
                            ringSizeDp = ringDp,
                            resetText = snapshot.weeklyResetCountdown,
                            showReset = isTall && style.showResetTimers,
                            horizontalCompact = isWide && !isTall,
                            style = style
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RingTileContent(
    label: String,
    ringBitmap: Bitmap,
    ringSizeDp: Int,
    resetText: String,
    showReset: Boolean,
    horizontalCompact: Boolean,
    style: WidgetStyleConfig
) {
    val muted = secondaryTextColor(style)
    if (horizontalCompact) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                provider = ImageProvider(ringBitmap),
                contentDescription = "$label ring",
                modifier = GlanceModifier.size(ringSizeDp.dp)
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = label,
                    maxLines = 1,
                    style = TextStyle(
                        color = primaryTextColor(style),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                if (style.showResetTimers) {
                    Text(
                        text = compactResetLabel(resetText),
                        maxLines = 1,
                        style = TextStyle(color = muted, fontSize = 10.sp)
                    )
                }
            }
        }
    } else {
        Column(
            modifier = GlanceModifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                maxLines = 1,
                style = TextStyle(
                    color = primaryTextColor(style),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            )
            Spacer(modifier = GlanceModifier.height(4.dp))
            Image(
                provider = ImageProvider(ringBitmap),
                contentDescription = "$label ring",
                modifier = GlanceModifier.size(ringSizeDp.dp)
            )
            if (showReset) {
                Spacer(modifier = GlanceModifier.height(4.dp))
                Text(
                    text = compactResetLabel(resetText, prefixWithIn = true),
                    maxLines = 1,
                    style = TextStyle(
                        color = muted,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center
                    )
                )
            }
        }
    }
}
