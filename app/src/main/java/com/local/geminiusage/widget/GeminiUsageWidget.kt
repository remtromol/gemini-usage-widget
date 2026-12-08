package com.local.geminiusage.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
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
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.data.WidgetConfigRepository
import com.local.geminiusage.data.WidgetStyleConfig
import com.local.geminiusage.data.WindowKind

/**
 * Variant 2: Responsive Dual Quota Widget (Session | Weekly aligned horizontally on wide layouts).
 */
class GeminiUsageWidget : GlanceAppWidget() {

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
                DualWidgetContent(snapshot = snapshot, style = style)
            }
        }
    }
}

@Composable
private fun DualWidgetContent(
    snapshot: UsageSnapshot,
    style: WidgetStyleConfig
) {
    val size = LocalSize.current
    val isWide = size.width >= 200.dp
    val isTall = size.height >= 95.dp

    StyledWidgetContainer(
        style = style,
        horizontalPadDp = if (isWide) 12 else 10,
        verticalPadDp = if (isTall) 10 else 7
    ) {
        if (snapshot.status == SyncStatus.SIGN_IN_REQUIRED) {
            SignInRequiredContent(detailed = isWide, style = style)
        } else if (!isWide && !isTall) {
            // Compact 2x1 dual pill
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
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
                Spacer(modifier = GlanceModifier.width(6.dp))
                RefreshIconButton(iconSizeDp = 14, tint = secondaryTextColor(style))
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
                    iconSizeDp = 15,
                    style = style
                )

                Spacer(modifier = GlanceModifier.height(if (isTall) 7.dp else 4.dp))

                val fontSp = if (isWide && isTall) 16 else 13
                val barDp = if (isTall) 7 else 6

                if (isWide) {
                    HorizontalDualTilesRow(
                        snapshot = snapshot,
                        style = style,
                        valueFontSp = fontSp,
                        barHeightDp = barDp,
                        showReset = true,
                        showWordSuffix = isTall
                    )
                } else {
                    InnerTileCard(style = style, padHorizontalDp = 8, padVerticalDp = 6) {
                        QuotaMetricBlock(
                            label = "Session",
                            percent = snapshot.sessionRemainingPercent,
                            level = snapshot.sessionLevel,
                            resetText = snapshot.sessionResetCountdown,
                            valueFontSp = fontSp,
                            barHeightDp = barDp,
                            showLeftSuffix = false,
                            style = style,
                            windowKind = WindowKind.SESSION
                        )
                    }
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    InnerTileCard(style = style, padHorizontalDp = 8, padVerticalDp = 6) {
                        QuotaMetricBlock(
                            label = "Weekly",
                            percent = snapshot.weeklyRemainingPercent,
                            level = snapshot.weeklyLevel,
                            resetText = snapshot.weeklyResetCountdown,
                            valueFontSp = fontSp,
                            barHeightDp = barDp,
                            showLeftSuffix = false,
                            style = style,
                            windowKind = WindowKind.WEEKLY
                        )
                    }
                }
            }
        }
    }
}
