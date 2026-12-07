package com.local.geminiusage.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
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
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.local.geminiusage.MainActivity
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot

/**
 * Variant 3: Responsive Session-Focused Compact Widget.
 */
class CompactQuotaWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(WidgetBreakpoints.ALL)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = UsageRepository(context).getSnapshot()
        provideContent {
            GlanceTheme {
                CompactWidgetBody(snapshot)
            }
        }
    }
}

class CompactQuotaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CompactQuotaWidget()
}

@Composable
private fun CompactWidgetBody(snapshot: UsageSnapshot) {
    val size = LocalSize.current
    val isWide = size.width >= 200.dp
    val isTall = size.height >= 95.dp
    val pct = snapshot.sessionRemainingPercent
    val barColor = quotaColorProvider(snapshot.sessionLevel)

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(20.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(horizontal = if (isWide) 14.dp else 11.dp, vertical = if (isTall) 10.dp else 7.dp),
        contentAlignment = Alignment.Center
    ) {
        if (snapshot.status == SyncStatus.SIGN_IN_REQUIRED) {
            SignInRequiredContent(detailed = isWide)
        } else if (isWide && !isTall) {
            // Wide 4x1: big % on left, bar + reset on right
            Row(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = pct?.let { "$it%" } ?: "--%",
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
                            text = "Session left",
                            modifier = GlanceModifier.defaultWeight(),
                            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp)
                        )
                        Text(
                            text = snapshot.formattedLastUpdated(),
                            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 10.sp)
                        )
                    }
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = (pct ?: 0) / 100f,
                        modifier = GlanceModifier.fillMaxWidth().height(7.dp).cornerRadius(4.dp),
                        color = barColor,
                        backgroundColor = TrackColorProvider
                    )
                    Spacer(modifier = GlanceModifier.height(3.dp))
                    Text(
                        text = snapshot.sessionResetCountdown.ifBlank { "Tap to sync" },
                        maxLines = 1,
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 10.sp)
                    )
                }
                Spacer(modifier = GlanceModifier.width(6.dp))
                RefreshIconButton(iconSizeDp = 15)
            }
        } else {
            // 2x1 or 2x2+: centered vertical gauge
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isTall) {
                    WidgetHeaderRow("Session", snapshot.formattedLastUpdated(), showUpdated = isWide, iconSizeDp = 15)
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = pct?.let { "$it% left" } ?: "--%",
                        style = TextStyle(
                            color = barColor,
                            fontSize = 24.sp,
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
                            text = pct?.let { "$it% left" } ?: "--%",
                            modifier = GlanceModifier.defaultWeight(),
                            style = TextStyle(
                                color = barColor,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        )
                        RefreshIconButton(iconSizeDp = 15)
                    }
                }

                Spacer(modifier = GlanceModifier.height(if (isTall) 8.dp else 5.dp))

                LinearProgressIndicator(
                    progress = (pct ?: 0) / 100f,
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(if (isTall) 8.dp else 6.dp)
                        .cornerRadius(4.dp),
                    color = barColor,
                    backgroundColor = TrackColorProvider
                )

                Spacer(modifier = GlanceModifier.height(if (isTall) 6.dp else 4.dp))

                Text(
                    text = snapshot.sessionResetCountdown.ifBlank { "Tap to sync" },
                    maxLines = 1,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = if (isTall) 11.sp else 10.sp,
                        textAlign = TextAlign.Center
                    )
                )
            }
        }
    }
}
