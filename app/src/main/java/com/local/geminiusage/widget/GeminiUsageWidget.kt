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
import com.local.geminiusage.MainActivity
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot

/**
 * Variant 2: Responsive Dual Quota Widget (Session + Weekly).
 */
class GeminiUsageWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(WidgetBreakpoints.ALL)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = UsageRepository(context).getSnapshot()
        provideContent {
            GlanceTheme {
                DualWidgetContent(snapshot = snapshot)
            }
        }
    }
}

@Composable
private fun DualWidgetContent(snapshot: UsageSnapshot) {
    val size = LocalSize.current
    val isWide = size.width >= 200.dp
    val isTall = size.height >= 95.dp

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(20.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(horizontal = if (isWide) 14.dp else 10.dp, vertical = if (isTall) 10.dp else 7.dp),
        contentAlignment = Alignment.Center
    ) {
        if (snapshot.status == SyncStatus.SIGN_IN_REQUIRED) {
            SignInRequiredContent(detailed = isWide)
        } else if (!isWide && !isTall) {
            // Compact 2x1 dual
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        PillBarRow("S", snapshot.sessionRemainingPercent, quotaColorProvider(snapshot.sessionLevel))
                        Spacer(modifier = GlanceModifier.height(5.dp))
                        PillBarRow("W", snapshot.weeklyRemainingPercent, quotaColorProvider(snapshot.weeklyLevel))
                    }
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    RefreshIconButton(iconSizeDp = 14)
                }
            }
        } else {
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WidgetHeaderRow(
                    title = if (isWide) "Gemini Quota" else "Gemini",
                    updatedText = snapshot.formattedLastUpdated(),
                    showUpdated = isWide,
                    iconSizeDp = 15
                )

                Spacer(modifier = GlanceModifier.height(if (isTall) 8.dp else 4.dp))

                val fontSp = if (isWide && isTall) 17 else 14
                val barDp = if (isTall) 8 else 6

                if (isWide && snapshot.hasWeekly) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        QuotaMetricBlock(
                            label = "Session",
                            percent = snapshot.sessionRemainingPercent,
                            level = snapshot.sessionLevel,
                            resetText = snapshot.sessionResetCountdown,
                            valueFontSp = fontSp,
                            barHeightDp = barDp,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Spacer(modifier = GlanceModifier.width(12.dp))
                        QuotaMetricBlock(
                            label = "Weekly",
                            percent = snapshot.weeklyRemainingPercent,
                            level = snapshot.weeklyLevel,
                            resetText = snapshot.weeklyResetCountdown,
                            valueFontSp = fontSp,
                            barHeightDp = barDp,
                            modifier = GlanceModifier.defaultWeight()
                        )
                    }
                } else {
                    QuotaMetricBlock(
                        label = "Session",
                        percent = snapshot.sessionRemainingPercent,
                        level = snapshot.sessionLevel,
                        resetText = snapshot.sessionResetCountdown,
                        valueFontSp = fontSp,
                        barHeightDp = barDp,
                        showLeftSuffix = isWide
                    )
                    if (snapshot.hasWeekly) {
                        Spacer(modifier = GlanceModifier.height(8.dp))
                        QuotaMetricBlock(
                            label = "Weekly",
                            percent = snapshot.weeklyRemainingPercent,
                            level = snapshot.weeklyLevel,
                            resetText = snapshot.weeklyResetCountdown,
                            valueFontSp = fontSp,
                            barHeightDp = barDp,
                            showLeftSuffix = isWide
                        )
                    }
                }
            }
        }
    }
}
