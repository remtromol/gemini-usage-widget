package com.local.geminiusage.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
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
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.data.WidgetConfigRepository
import com.local.geminiusage.data.WidgetStyleConfig
import com.local.geminiusage.data.WindowKind

/**
 * Variant 9: True 1x1 Icon-Sized Concentric Micro-Badge Widget.
 *
 * Fits in a single 1x1 launcher icon slot!
 * - Outer ring = Session quota
 * - Inner ring = Weekly quota
 * - Center number = bottleneck quota (whichever window has less remaining %)
 * Expands cleanly with S / W labels if stretched to 2x1+.
 */
class MicroBadgeWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(52.dp, 52.dp),   // 1x1 single-icon grid cell
            DpSize(110.dp, 56.dp),  // 2x1
            DpSize(140.dp, 110.dp)  // 2x2+
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appContext = context.applicationContext
        val usageRepo = UsageRepository(appContext)
        val configRepo = WidgetConfigRepository(appContext)
        val initialSnapshot = usageRepo.getSnapshot()
        val initialStyle = configRepo.getGlobalConfig()

        provideContent {
            val snapshot by usageRepo.usageFlow.collectAsState(initial = initialSnapshot)
            val style by configRepo.globalConfigFlow.collectAsState(initial = initialStyle)
            val badgeBmp = remember(snapshot, style) { prepareMicroBadgeBitmap(appContext, snapshot, style) }
            GlanceTheme {
                MicroBadgeBody(
                    snapshot = snapshot,
                    style = style,
                    badgeBitmap = badgeBmp
                )
            }
        }
    }
}

class MicroBadgeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MicroBadgeWidget()
}

internal fun prepareMicroBadgeBitmap(
    context: Context,
    snapshot: UsageSnapshot,
    style: WidgetStyleConfig
): Bitmap {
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

    val sRem = snapshot.sessionRemainingPercent
    val wRem = snapshot.weeklyRemainingPercent
    val bottleneckIsWeekly = wRem != null && (sRem == null || wRem < sRem)
    val bottleneckRem = if (bottleneckIsWeekly) wRem else (sRem ?: wRem)
    val centerColor = if (bottleneckIsWeekly) wColor else sColor

    val centerLabel = if (snapshot.status == SyncStatus.SIGN_IN_REQUIRED) {
        "!"
    } else {
        style.formatPercentValue(bottleneckRem, includeWord = false)
    }

    return WidgetBitmapRenderer.renderConcentricDualRings(
        outerFraction = style.progressFraction(sRem),
        innerFraction = style.progressFraction(wRem),
        outerColorArgb = sColor,
        innerColorArgb = wColor,
        trackColorArgb = track,
        centerText = centerLabel,
        centerTextColorArgb = centerColor,
        sizePx = 176
    )
}

@Composable
private fun MicroBadgeBody(
    snapshot: UsageSnapshot,
    style: WidgetStyleConfig,
    badgeBitmap: Bitmap
) {
    val size = LocalSize.current
    val isWide = size.width >= 105.dp
    val isTall = size.height >= 95.dp

    StyledWidgetContainer(
        style = style.copy(cornerRadiusDp = style.cornerRadiusDp.coerceAtLeast(22)),
        horizontalPadDp = if (isWide) 10 else 4,
        verticalPadDp = 4
    ) {
        if (!isWide) {
            // Pure 1x1 icon badge
            val ringDp = if (isTall) 64 else 50
            Box(
                modifier = GlanceModifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(badgeBitmap),
                    contentDescription = "Gemini Session and Weekly concentric badge",
                    modifier = GlanceModifier.size(ringDp.dp)
                )
            }
        } else {
            // Stretched to 2x1+: Concentric badge on left + S / W legend on right
            Row(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    provider = ImageProvider(badgeBitmap),
                    contentDescription = "Gemini concentric badge",
                    modifier = GlanceModifier.size(if (isTall) 62.dp else 46.dp)
                )
                Spacer(modifier = GlanceModifier.width(8.dp))
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = "S · ${style.formatPercentValue(snapshot.sessionRemainingPercent, false)}",
                        maxLines = 1,
                        style = TextStyle(
                            color = quotaColorProvider(snapshot.sessionLevel, style.accentPalette, WindowKind.SESSION),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "W · ${style.formatPercentValue(snapshot.weeklyRemainingPercent, false)}",
                        maxLines = 1,
                        style = TextStyle(
                            color = quotaColorProvider(snapshot.weeklyLevel, style.accentPalette, WindowKind.WEEKLY),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
                RefreshIconButton(iconSizeDp = 13, tint = secondaryTextColor(style))
            }
        }
    }
}
