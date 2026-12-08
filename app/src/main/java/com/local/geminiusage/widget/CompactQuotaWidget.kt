package com.local.geminiusage.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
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
 * Variant 3: Responsive Session-Focused Compact Widget (with subtle Weekly badge hint).
 */
class CompactQuotaWidget : GlanceAppWidget() {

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
            GlanceTheme {
                CompactWidgetBody(snapshot = snapshot, style = style)
            }
        }
    }
}

class CompactQuotaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CompactQuotaWidget()
}

@Composable
private fun CompactWidgetBody(
    snapshot: UsageSnapshot,
    style: WidgetStyleConfig
) {
    val size = LocalSize.current
    val isWide = size.width >= 200.dp
    val isTall = size.height >= 95.dp
    val pct = snapshot.sessionRemainingPercent
    val barColor = quotaColorProvider(snapshot.sessionLevel, style.accentPalette, WindowKind.SESSION)
    val muted = secondaryTextColor(style)
    val modeLabel = if (style.displayMode == QuotaDisplayMode.USED) "Session used" else "Session left"

    StyledWidgetContainer(
        style = style,
        horizontalPadDp = if (isWide) 14 else 11,
        verticalPadDp = if (isTall) 10 else 7
    ) {
        if (snapshot.status == SyncStatus.SIGN_IN_REQUIRED) {
            SignInRequiredContent(detailed = isWide, style = style)
        } else if (isWide && !isTall) {
            // Wide 4x1: big % on left, bar + reset + weekly pill on right
            Row(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = style.formatPercentValue(pct, includeWord = false),
                    style = TextStyle(
                        color = barColor,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.width(12.dp))
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = modeLabel,
                            modifier = GlanceModifier.defaultWeight(),
                            style = TextStyle(color = muted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        )
                        val weeklyHint = snapshot.weeklyRemainingPercent?.let {
                            "W: ${style.formatPercentValue(it, includeWord = false)}"
                        }.orEmpty()
                        if (weeklyHint.isNotBlank()) {
                            Text(
                                text = weeklyHint,
                                style = TextStyle(
                                    color = quotaColorProvider(snapshot.weeklyLevel, style.accentPalette, WindowKind.WEEKLY),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = style.progressFraction(pct),
                        modifier = GlanceModifier.fillMaxWidth().height(7.dp).cornerRadius(4.dp),
                        color = barColor,
                        backgroundColor = trackColorFor(style)
                    )
                    if (style.showResetTimers) {
                        Spacer(modifier = GlanceModifier.height(3.dp))
                        Text(
                            text = if (snapshot.sessionResetCountdown.isBlank()) "Tap to sync" else compactResetLabel(snapshot.sessionResetCountdown, prefixWithIn = true),
                            maxLines = 1,
                            style = TextStyle(color = muted, fontSize = 10.sp)
                        )
                    }
                }
                Spacer(modifier = GlanceModifier.width(6.dp))
                RefreshIconButton(iconSizeDp = 15, tint = muted)
            }
        } else {
            // 2x1 or 2x2+: centered vertical gauge
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isTall) {
                    WidgetHeaderRow("Session", snapshot.formattedLastUpdated(), showUpdated = isWide, iconSizeDp = 15, style = style)
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = style.formatPercentValue(pct, includeWord = true),
                        style = TextStyle(
                            color = barColor,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    )
                } else {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(modifier = GlanceModifier.width(18.dp))
                        Text(
                            text = style.formatPercentValue(pct, includeWord = true),
                            modifier = GlanceModifier.defaultWeight(),
                            style = TextStyle(
                                color = barColor,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        )
                        RefreshIconButton(iconSizeDp = 14, tint = muted)
                    }
                }

                Spacer(modifier = GlanceModifier.height(if (isTall) 7.dp else 4.dp))

                LinearProgressIndicator(
                    progress = style.progressFraction(pct),
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(if (isTall) 8.dp else 6.dp)
                        .cornerRadius(4.dp),
                    color = barColor,
                    backgroundColor = trackColorFor(style)
                )

                if (style.showResetTimers) {
                    Spacer(modifier = GlanceModifier.height(if (isTall) 5.dp else 3.dp))
                    Text(
                        text = if (snapshot.sessionResetCountdown.isBlank()) "Tap to sync" else compactResetLabel(snapshot.sessionResetCountdown, prefixWithIn = true),
                        maxLines = 1,
                        style = TextStyle(
                            color = muted,
                            fontSize = if (isTall) 11.sp else 10.sp,
                            textAlign = TextAlign.Center
                        )
                    )
                }
            }
        }
    }
}
