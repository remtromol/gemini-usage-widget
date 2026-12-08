package com.local.geminiusage.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.local.geminiusage.data.DailyWarningLevel
import com.local.geminiusage.data.RiskLevel
import com.local.geminiusage.data.UsageAnalytics
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.data.WindowForecast
import com.local.geminiusage.data.WindowKind
import com.local.geminiusage.ui.theme.riskStatusColor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun ForecastScreen(snapshot: UsageSnapshot) {
    val context = LocalContext.current
    val activity = remember(context) { context.findHostActivity() }
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    var keepScreenAwake by rememberSaveable { mutableStateOf(false) }

    // Keep screen awake (prevents screen lock/sleep) while checked on the Forecast tab
    DisposableEffect(keepScreenAwake, activity, view) {
        view.keepScreenOn = keepScreenAwake
        if (keepScreenAwake) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            view.keepScreenOn = false
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val now = System.currentTimeMillis()
    val sessionForecast = remember(snapshot, now) {
        snapshot.sessionRemainingPercent?.let {
            UsageAnalytics.compute(
                kind = WindowKind.SESSION,
                remainingPercent = it,
                resetsAtMillis = snapshot.sessionResetsAtMillis,
                samples = snapshot.sessionHistory,
                nowMillis = now
            )
        }
    }
    val weeklyForecast = remember(snapshot, now) {
        snapshot.weeklyRemainingPercent?.let {
            UsageAnalytics.compute(
                kind = WindowKind.WEEKLY,
                remainingPercent = it,
                resetsAtMillis = snapshot.weeklyResetsAtMillis,
                samples = snapshot.weeklyHistory,
                nowMillis = now
            )
        }
    }

    var selectedGraphWindow by rememberSaveable { mutableStateOf(WindowKind.SESSION.name) }
    val activeGraphKind = when {
        selectedGraphWindow == WindowKind.WEEKLY.name && weeklyForecast != null -> WindowKind.WEEKLY
        sessionForecast != null -> WindowKind.SESSION
        weeklyForecast != null -> WindowKind.WEEKLY
        else -> null
    }
    val activeGraphForecast = when (activeGraphKind) {
        WindowKind.SESSION -> sessionForecast
        WindowKind.WEEKLY -> weeklyForecast
        null -> null
    }

    if (isLandscape) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Left-aligned header: "Forecast" + "Keep screen awake" checkbox right beside it
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Forecast",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    KeepAwakeCheckbox(
                        checked = keepScreenAwake,
                        onCheckedChange = { keepScreenAwake = it }
                    )
                }

                if (activeGraphForecast?.confidence == "learning") {
                    Text(
                        text = "Learning pace…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (sessionForecast == null && weeklyForecast == null) {
                EmptyForecastCard()
                return
            }

            // Two-Column Landscape Dashboard:
            // Left: Combined Session (top) + Weekly (underneath) summaries & metrics
            // Right: Graph card with Session / Weekly tabs on top
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.46f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (sessionForecast != null) {
                        WindowSummarySection(
                            sectionTitle = "Session · 5h window",
                            forecast = sessionForecast,
                            resetText = snapshot.sessionResetCountdown,
                            nowMillis = now,
                            compact = true
                        )
                    }
                    if (weeklyForecast != null) {
                        WindowSummarySection(
                            sectionTitle = "Weekly · 7d cap",
                            forecast = weeklyForecast,
                            resetText = snapshot.weeklyResetCountdown,
                            nowMillis = now,
                            compact = true
                        )
                    }
                }

                if (activeGraphForecast != null && activeGraphKind != null) {
                    TabbedTrendProjectionCard(
                        sessionForecast = sessionForecast,
                        weeklyForecast = weeklyForecast,
                        activeKind = activeGraphKind,
                        activeForecast = activeGraphForecast,
                        onSelectKind = { selectedGraphWindow = it.name },
                        fillHeight = true,
                        modifier = Modifier
                            .weight(0.54f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Forecast",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    KeepAwakeCheckbox(
                        checked = keepScreenAwake,
                        onCheckedChange = { keepScreenAwake = it }
                    )
                }
                if (activeGraphForecast?.confidence == "learning") {
                    Text(
                        text = "Learning pace…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (sessionForecast == null && weeklyForecast == null) {
                EmptyForecastCard()
                return
            }

            if (sessionForecast != null) {
                WindowSummarySection(
                    sectionTitle = "Session · 5h window",
                    forecast = sessionForecast,
                    resetText = snapshot.sessionResetCountdown,
                    nowMillis = now,
                    compact = false
                )
            }

            if (weeklyForecast != null) {
                WindowSummarySection(
                    sectionTitle = "Weekly · 7d cap",
                    forecast = weeklyForecast,
                    resetText = snapshot.weeklyResetCountdown,
                    nowMillis = now,
                    compact = false
                )
            }

            if (activeGraphForecast != null && activeGraphKind != null) {
                TabbedTrendProjectionCard(
                    sessionForecast = sessionForecast,
                    weeklyForecast = weeklyForecast,
                    activeKind = activeGraphKind,
                    activeForecast = activeGraphForecast,
                    onSelectKind = { selectedGraphWindow = it.name },
                    fillHeight = false
                )
            }
        }
    }
}

@Composable
private fun EmptyForecastCard() {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "No usage data yet. Open the Usage tab and tap Sign In to Google Gemini (or import session cookies in Settings) to start tracking.",
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun WindowSummarySection(
    sectionTitle: String,
    forecast: WindowForecast,
    resetText: String,
    nowMillis: Long,
    compact: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(riskStatusColor(forecast.riskLevel))
            )
            Text(
                text = sectionTitle,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        ForecastSummaryCard(
            forecast = forecast,
            resetText = resetText,
            nowMillis = nowMillis,
            compact = compact
        )

        MetricsRow(forecast = forecast, compact = compact)
    }
}

@Composable
private fun KeepAwakeCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
        Text(
            text = "Keep screen awake",
            style = MaterialTheme.typography.labelLarge
        )
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

@Composable
private fun ForecastSummaryCard(
    forecast: WindowForecast,
    resetText: String,
    nowMillis: Long,
    compact: Boolean = false
) {
    val riskColor = riskStatusColor(forecast.riskLevel)
    val headlineColor = if (forecast.riskLevel == RiskLevel.LOW) {
        MaterialTheme.colorScheme.onSurface
    } else riskColor

    val etaHeadline = UsageAnalytics.formatEtaHeadline(forecast, resetText, nowMillis)
    val warningBanner = UsageAnalytics.formatDailyWarning(forecast)

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(if (compact) 11.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = headlineColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = etaHeadline,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = headlineColor
                )
            }

            if (warningBanner != null) {
                val warnColor = if (forecast.dailyWarningLevel == DailyWarningLevel.EXCEEDED) {
                    riskStatusColor(RiskLevel.HIGH)
                } else riskStatusColor(RiskLevel.MODERATE)

                Surface(
                    color = warnColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = warnColor,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = warningBanner,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = warnColor
                        )
                    }
                }
            }

            val mainFrac = (forecast.projectedRemainingClamped / 100.0).toFloat().coerceIn(0f, 1f)
            val loFrac = (forecast.projectedRemainingLow / 100.0).toFloat().coerceIn(0f, 1f)
            val hiFrac = (forecast.projectedRemainingHigh / 100.0).toFloat().coerceIn(0f, 1f)
            val trackBg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
            ) {
                drawRect(color = trackBg)
                val bandStart = size.width * loFrac
                val bandWidth = max(0f, size.width * (hiFrac - loFrac))
                if (bandWidth > 0f) {
                    drawRect(
                        color = riskColor.copy(alpha = 0.30f),
                        topLeft = Offset(bandStart, 0f),
                        size = Size(bandWidth, size.height)
                    )
                }
                drawRect(
                    color = riskColor,
                    topLeft = Offset.Zero,
                    size = Size(size.width * mainFrac, size.height)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Est. left at reset",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val mainVal = forecast.projectedRemainingClamped.roundToInt()
                val lo = forecast.projectedRemainingLow.roundToInt()
                val hi = forecast.projectedRemainingHigh.roundToInt()
                val rangeText = if (hi - lo >= 2) "$mainVal% left ($lo%–$hi%)" else "$mainVal% left"
                Text(
                    text = rangeText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = riskColor
                )
            }
        }
    }
}

@Composable
private fun MetricsRow(forecast: WindowForecast, compact: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (forecast.isDailyWindow) {
            val used24Color = when (forecast.dailyWarningLevel) {
                DailyWarningLevel.EXCEEDED, DailyWarningLevel.DEPLETED -> riskStatusColor(RiskLevel.HIGH)
                DailyWarningLevel.APPROACHING -> riskStatusColor(RiskLevel.MODERATE)
                DailyWarningLevel.OK -> MaterialTheme.colorScheme.onSurface
            }
            StatTile(
                label = "Last 24h",
                value = UsageAnalytics.formatPercent(forecast.usedLast24h),
                valueColor = used24Color,
                compact = compact,
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = "Daily Pace",
                value = UsageAnalytics.formatDailyRate(forecast.burnRatePerDay),
                compact = compact,
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = if (forecast.dailyBudgetMode == "dynamic") "Allowance" else "Daily Budget",
                value = UsageAnalytics.formatDailyRate(forecast.dailyBudgetPerDay),
                compact = compact,
                modifier = Modifier.weight(1f)
            )
        } else {
            StatTile(
                label = "Burn Rate",
                value = UsageAnalytics.formatHourlyRate(forecast.burnRatePerHour),
                compact = compact,
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = "Safe Pace",
                value = UsageAnalytics.formatHourlyRate(forecast.safePacePerHour),
                compact = compact,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    ElevatedCard(modifier = modifier) {
        Column(modifier = Modifier.padding(if (compact) 9.dp else 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TabbedTrendProjectionCard(
    sessionForecast: WindowForecast?,
    weeklyForecast: WindowForecast?,
    activeKind: WindowKind,
    activeForecast: WindowForecast,
    onSelectKind: (WindowKind) -> Unit,
    fillHeight: Boolean = false,
    modifier: Modifier = Modifier
) {
    val lineColor = riskStatusColor(activeForecast.riskLevel)
    val guideColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
    val paceGuideColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)

    val paceLabel = activeForecast.paceDelta?.roundToInt()?.let { delta ->
        when {
            delta >= 2 -> "+${delta}% buffer"
            delta <= -2 -> "${abs(delta)}% over pace"
            else -> "${activeForecast.sampleCount} readings"
        }
    } ?: if (activeForecast.sampleCount > 0) "${activeForecast.sampleCount} readings" else "Live snapshot"

    val availableTabs = buildList {
        if (sessionForecast != null) add(WindowKind.SESSION to sessionForecast)
        if (weeklyForecast != null) add(WindowKind.WEEKLY to weeklyForecast)
    }
    val selectedTabIndex = availableTabs.indexOfFirst { it.first == activeKind }.coerceAtLeast(0)

    ElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .then(if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
        ) {
            // Graph Tabs on top of the chart (Session | Weekly)
            if (availableTabs.size > 1) {
                TabRow(selectedTabIndex = selectedTabIndex) {
                    availableTabs.forEach { (kind, fc) ->
                        val tabLabel = if (kind == WindowKind.SESSION) "Session Graph" else "Weekly Graph"
                        Tab(
                            selected = kind == activeKind,
                            onClick = { onSelectKind(kind) },
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(riskStatusColor(fc.riskLevel))
                                    )
                                    Text(
                                        text = tabLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (kind == activeKind) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .then(if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Usage Trend & Projection (Used %)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = paceLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Canvas(
                    modifier = if (fillHeight) {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                    }
                ) {
                    val padTop = 8.dp.toPx()
                    val padBottom = 8.dp.toPx()
                    val padLeft = 4.dp.toPx()
                    val padRight = 4.dp.toPx()
                    val plotW = size.width - padLeft - padRight
                    val plotH = size.height - padTop - padBottom
                    if (plotW <= 4f || plotH <= 4f) return@Canvas

                    fun yFor(usedPct: Double): Float {
                        val c = usedPct.coerceIn(0.0, 100.0).toFloat()
                        return padTop + plotH * (1f - c / 100f)
                    }

                    val dashGuide = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    drawLine(guideColor, Offset(padLeft, yFor(100.0)), Offset(padLeft + plotW, yFor(100.0)), 1.5f, pathEffect = dashGuide)
                    drawLine(guideColor, Offset(padLeft, yFor(50.0)), Offset(padLeft + plotW, yFor(50.0)), 1.5f, pathEffect = dashGuide)

                    val pts = activeForecast.historyPoints
                    if (pts.isEmpty()) return@Canvas

                    val historyW = plotW * 0.72f
                    val projStartX = padLeft + historyW
                    val projEndX = padLeft + plotW

                    val expectedNow = activeForecast.expectedUsedNow
                    if (expectedNow != null) {
                        val pacePath = Path().apply {
                            moveTo(padLeft, yFor(0.0))
                            lineTo(projStartX, yFor(expectedNow))
                            lineTo(projEndX, yFor(100.0))
                        }
                        drawPath(
                            path = pacePath,
                            color = paceGuideColor,
                            style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 9f), 0f))
                        )
                    }

                    val coords = if (pts.size == 1) {
                        listOf(
                            Offset(padLeft, yFor(pts[0].usedPercent)),
                            Offset(projStartX, yFor(pts[0].usedPercent))
                        )
                    } else {
                        val tMin = pts.first().timeMillis
                        val tMax = max(pts.last().timeMillis, tMin + 1L)
                        pts.map { pt ->
                            val frac = (pt.timeMillis - tMin).toFloat() / (tMax - tMin).toFloat()
                            Offset(padLeft + frac * historyW, yFor(pt.usedPercent))
                        }
                    }

                    val fillPath = Path().apply {
                        moveTo(coords.first().x, padTop + plotH)
                        coords.forEach { lineTo(it.x, it.y) }
                        lineTo(coords.last().x, padTop + plotH)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.02f)),
                            startY = padTop,
                            endY = padTop + plotH
                        )
                    )

                    val linePath = Path().apply {
                        moveTo(coords.first().x, coords.first().y)
                        for (i in 1 until coords.size) lineTo(coords[i].x, coords[i].y)
                    }
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    val lastPt = coords.last()
                    val lastUsed = pts.last().usedPercent
                    val projVal = activeForecast.projectedUsedAtReset
                    val targetPct = projVal.coerceIn(lastUsed, 100.0)
                    val targetX = if (projVal > 100.0 && projVal > lastUsed) {
                        val fracTo100 = ((100.0 - lastUsed) / (projVal - lastUsed)).toFloat().coerceIn(0.15f, 1f)
                        projStartX + fracTo100 * (projEndX - projStartX)
                    } else projEndX

                    drawLine(
                        color = lineColor.copy(alpha = 0.8f),
                        start = lastPt,
                        end = Offset(targetX, yFor(targetPct)),
                        strokeWidth = 4f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )

                    drawCircle(color = lineColor, radius = 6.5f, center = lastPt)
                }
            }
        }
    }
}
