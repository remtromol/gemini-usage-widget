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
import com.local.geminiusage.data.SyncStatus
import com.local.geminiusage.data.UsageAnalytics
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.data.WidgetConfigRepository
import com.local.geminiusage.data.WidgetStyleConfig
import com.local.geminiusage.data.WindowForecast
import com.local.geminiusage.data.WindowKind

/**
 * Variant 7: Sparkline Trend & Projection Widget.
 *
 * Displays horizontal Session & Weekly pills at the top and a live Canvas-rendered
 * historical usage sparkline + dashed reset projection curve right on the home screen.
 */
class SparklineQuotaWidget : GlanceAppWidget() {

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
            val (sessionForecast, weeklyForecast) = remember(snapshot, now) {
                computeForecasts(snapshot, now)
            }
            val focus = remember(sessionForecast, weeklyForecast) {
                UsageAnalytics.pickFocusForecast(sessionForecast, weeklyForecast)
            }
            val sparkBitmap = remember(focus, style) {
                focus?.let { fc ->
                    val lineArgb = resolveRiskColorArgb(appContext, fc.riskLevel, style.themeStyle)
                    val guideArgb = resolveTrackArgb(appContext, style)
                    WidgetBitmapRenderer.renderSparkline(
                        forecast = fc,
                        lineColorArgb = lineArgb,
                        guideColorArgb = guideArgb,
                        widthPx = 460,
                        heightPx = 128
                    )
                }
            }

            GlanceTheme {
                SparklineWidgetBody(
                    snapshot = snapshot,
                    style = style,
                    focusForecast = focus,
                    sparkBitmap = sparkBitmap,
                    nowMillis = now
                )
            }
        }
    }
}

class SparklineQuotaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SparklineQuotaWidget()
}

@Composable
internal fun SparklineWidgetBody(
    snapshot: UsageSnapshot,
    style: WidgetStyleConfig,
    focusForecast: WindowForecast?,
    sparkBitmap: Bitmap?,
    nowMillis: Long
) {
    val size = LocalSize.current
    val isWide = size.width >= 200.dp
    val isTall = size.height >= 95.dp
    val isLarge = size.height >= 160.dp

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
                val focusName = if (focusForecast?.kind == WindowKind.WEEKLY) "Weekly Trend" else "Session Trend"
                WidgetHeaderRow(
                    title = if (isWide) "Gemini · $focusName" else focusName,
                    updatedText = snapshot.formattedLastUpdated(nowMillis),
                    showUpdated = isWide,
                    iconSizeDp = 14,
                    style = style
                )

                Spacer(modifier = GlanceModifier.height(4.dp))

                // Horizontal Session | Weekly summary strip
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
                                text = style.formatPercentValue(snapshot.sessionRemainingPercent, includeWord = false),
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
                                text = style.formatPercentValue(snapshot.weeklyRemainingPercent, includeWord = false),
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

                if (sparkBitmap != null && isTall) {
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    Image(
                        provider = ImageProvider(sparkBitmap),
                        contentDescription = "Usage burn and projection sparkline",
                        contentScale = ContentScale.FillBounds,
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .height(if (isLarge) 64.dp else 44.dp)
                    )
                }

                if (focusForecast != null && isTall) {
                    val resetTxt = if (focusForecast.kind == WindowKind.WEEKLY) {
                        snapshot.weeklyResetCountdown
                    } else {
                        snapshot.sessionResetCountdown
                    }
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    ForecastFooterBlock(
                        forecast = focusForecast,
                        resetText = resetTxt,
                        nowMillis = nowMillis,
                        compact = !isLarge,
                        style = style
                    )
                }
            }
        }
    }
}
