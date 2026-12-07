package com.local.geminiusage.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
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
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import com.local.geminiusage.MainActivity
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot

/**
 * Variant 5: Responsive Ultra-Compact Dual Pill (Session + Weekly).
 */
class MiniPillWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(WidgetBreakpoints.ALL)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = UsageRepository(context).getSnapshot()
        provideContent {
            GlanceTheme {
                MiniPillBody(snapshot)
            }
        }
    }
}

class MiniPillWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MiniPillWidget()
}

@Composable
private fun MiniPillBody(snapshot: UsageSnapshot) {
    val size = LocalSize.current
    val isWide = size.width >= 200.dp
    val isTall = size.height >= 95.dp

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(24.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        if (snapshot.status == SyncStatus.SIGN_IN_REQUIRED) {
            SignInRequiredContent(detailed = isWide)
        } else if (isTall && !isWide) {
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WidgetHeaderRow("Quota", "", showUpdated = false, iconSizeDp = 14)
                Spacer(modifier = GlanceModifier.height(6.dp))
                QuotaMetricBlock(
                    label = "Session",
                    percent = snapshot.sessionRemainingPercent,
                    level = snapshot.sessionLevel,
                    resetText = snapshot.sessionResetCountdown,
                    valueFontSp = 12,
                    barHeightDp = 6,
                    showLeftSuffix = false
                )
                Spacer(modifier = GlanceModifier.height(6.dp))
                QuotaMetricBlock(
                    label = "Weekly",
                    percent = snapshot.weeklyRemainingPercent,
                    level = snapshot.weeklyLevel,
                    resetText = snapshot.weeklyResetCountdown,
                    valueFontSp = 12,
                    barHeightDp = 6,
                    showLeftSuffix = false
                )
            }
        } else {
            val sReset = if (isWide) snapshot.sessionResetCountdown.removePrefix("Resets ").trim() else ""
            val wReset = if (isWide) snapshot.weeklyResetCountdown.removePrefix("Resets ").trim() else ""
            Row(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = GlanceModifier.defaultWeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PillBarRow(
                        tag = if (isWide) "Session" else "S",
                        percent = snapshot.sessionRemainingPercent,
                        barColor = quotaColorProvider(snapshot.sessionLevel),
                        resetHint = sReset
                    )
                    Spacer(modifier = GlanceModifier.height(if (isTall) 10.dp else 6.dp))
                    PillBarRow(
                        tag = if (isWide) "Weekly " else "W",
                        percent = snapshot.weeklyRemainingPercent,
                        barColor = quotaColorProvider(snapshot.weeklyLevel),
                        resetHint = wReset
                    )
                }
                Spacer(modifier = GlanceModifier.width(8.dp))
                RefreshIconButton(iconSizeDp = 14)
            }
        }
    }
}
