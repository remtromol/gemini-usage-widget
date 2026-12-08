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
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.width
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.data.WidgetConfigRepository
import com.local.geminiusage.data.WidgetStyleConfig
import com.local.geminiusage.data.WindowKind

/**
 * Variant 5: Responsive Ultra-Compact Dual Pill (Session + Weekly).
 */
class MiniPillWidget : GlanceAppWidget() {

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
                MiniPillBody(snapshot = snapshot, style = style)
            }
        }
    }
}

class MiniPillWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MiniPillWidget()
}

@Composable
private fun MiniPillBody(
    snapshot: UsageSnapshot,
    style: WidgetStyleConfig
) {
    val size = LocalSize.current
    val isWide = size.width >= 200.dp
    val isTall = size.height >= 95.dp

    StyledWidgetContainer(
        style = style.copy(cornerRadiusDp = 24),
        horizontalPadDp = 12,
        verticalPadDp = 8
    ) {
        if (snapshot.status == SyncStatus.SIGN_IN_REQUIRED) {
            SignInRequiredContent(detailed = isWide, style = style)
        } else if (isTall && !isWide) {
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WidgetHeaderRow("Quota", "", showUpdated = false, iconSizeDp = 14, style = style)
                Spacer(modifier = GlanceModifier.height(6.dp))
                QuotaMetricBlock(
                    label = "Session",
                    percent = snapshot.sessionRemainingPercent,
                    level = snapshot.sessionLevel,
                    resetText = snapshot.sessionResetCountdown,
                    valueFontSp = 12,
                    barHeightDp = 6,
                    showLeftSuffix = false,
                    style = style,
                    windowKind = WindowKind.SESSION
                )
                Spacer(modifier = GlanceModifier.height(6.dp))
                QuotaMetricBlock(
                    label = "Weekly",
                    percent = snapshot.weeklyRemainingPercent,
                    level = snapshot.weeklyLevel,
                    resetText = snapshot.weeklyResetCountdown,
                    valueFontSp = 12,
                    barHeightDp = 6,
                    showLeftSuffix = false,
                    style = style,
                    windowKind = WindowKind.WEEKLY
                )
            }
        } else {
            val sReset = if (isWide) snapshot.sessionResetCountdown else ""
            val wReset = if (isWide) snapshot.weeklyResetCountdown else ""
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
                        barColor = quotaColorProvider(snapshot.sessionLevel, style.accentPalette, WindowKind.SESSION),
                        resetHint = sReset,
                        style = style
                    )
                    Spacer(modifier = GlanceModifier.height(if (isTall) 10.dp else 6.dp))
                    PillBarRow(
                        tag = if (isWide) "Weekly " else "W",
                        percent = snapshot.weeklyRemainingPercent,
                        barColor = quotaColorProvider(snapshot.weeklyLevel, style.accentPalette, WindowKind.WEEKLY),
                        resetHint = wReset,
                        style = style
                    )
                }
                Spacer(modifier = GlanceModifier.width(8.dp))
                RefreshIconButton(iconSizeDp = 14, tint = secondaryTextColor(style))
            }
        }
    }
}
