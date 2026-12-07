package com.local.geminiusage.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

    var selectedWindow by rememberSaveable { mutableStateOf(WindowKind.SESSION.name) }
    val activeKind = if (selectedWindow == WindowKind.WEEKLY.name && weeklyForecast != null) {
        WindowKind.WEEKLY
    } else if (sessionForecast != null) {
        WindowKind.SESSION
    } else if (weeklyForecast != null) {
        WindowKind.WEEKLY
    } else {
        null
    }

    val activeForecast = when (activeKind) {
        WindowKind.SESSION -> sessionForecast
        WindowKind.WEEKLY -> weeklyForecast
        null -> null
    }
    val activeResetText = when (activeKind) {
        WindowKind.SESSION -> snapshot.sessionResetCountdown
        WindowKind.WEEKLY -> snapshot.weeklyResetCountdown
        null -> ""
    }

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
            Text(
                text = "Usage Statistics & Forecast",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            if (activeForecast?.confidence == "learning") {
                Text(
                    text = "Learning pace…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (activeForecast == null) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "No usage data yet. Open the Usage tab and tap Sign In to Google Gemini (or import session cookies in Settings) to start tracking.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (sessionForecast != null) {
                WindowPill(
                    label = "Session",
                    selected = activeKind == WindowKind.SESSION,
                    riskLevel = sessionForecast.riskLevel,
                    onClick = { selectedWindow = WindowKind.SESSION.name }
                )
            }
            if (weeklyForecast != null) {
                WindowPill(
                    label = "Weekly",
                    selected = activeKind == WindowKind.WEEKLY,
                    riskLevel = weeklyForecast.riskLevel,
                    onClick = { selectedWindow = WindowKind.WEEKLY.name }
                )
            }
        }

        ForecastSummaryCard(
            forecast = activeForecast,
            resetText = activeResetText,
            nowMillis = now
        )

        MetricsRow(forecast = activeForecast)

        TrendProjectionCard(forecast = activeForecast)
    }
}

@Composable
private fun WindowPill(
    label: String,
    selected: Boolean,
    riskLevel: RiskLevel,
    onClick: () -> Unit
) {
    val dotColor = riskStatusColor(riskLevel)
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
    )
}

@Composable
private fun ForecastSummaryCard(
    forecast: WindowForecast,
    resetText: String,
    nowMillis: Long
) {
    val riskColor = riskStatusColor(forecast.riskLevel)
    val headlineColor = if (forecast.riskLevel == RiskLevel.LOW) {
        MaterialTheme.colorScheme.onSurface
    } else riskColor

    val etaHeadline = UsageAnalytics.formatEtaHeadline(forecast, resetText, nowMillis)
    val warningBanner = UsageAnalytics.formatDailyWarning(forecast)

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = headlineColor,
                    modifier = Modifier.size(18.dp)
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
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = warnColor,
                            modifier = Modifier.size(16.dp)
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
                    .height(8.dp)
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
private fun MetricsRow(forecast: WindowForecast) {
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
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = "Daily Pace",
                value = UsageAnalytics.formatDailyRate(forecast.burnRatePerDay),
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = if (forecast.dailyBudgetMode == "dynamic") "Allowance" else "Daily Budget",
                value = UsageAnalytics.formatDailyRate(forecast.dailyBudgetPerDay),
                modifier = Modifier.weight(1f)
            )
        } else {
            StatTile(
                label = "Burn Rate",
                value = UsageAnalytics.formatHourlyRate(forecast.burnRatePerHour),
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = "Safe Pace",
                value = UsageAnalytics.formatHourlyRate(forecast.safePacePerHour),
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
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    ElevatedCard(modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TrendProjectionCard(forecast: WindowForecast) {
    val lineColor = riskStatusColor(forecast.riskLevel)
    val guideColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
    val paceGuideColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)

    val paceLabel = forecast.paceDelta?.roundToInt()?.let { delta ->
        when {
            delta >= 2 -> "+${delta}% buffer"
            delta <= -2 -> "${abs(delta)}% over pace"
            else -> "${forecast.sampleCount} readings"
        }
    } ?: if (forecast.sampleCount > 0) "${forecast.sampleCount} readings" else "Live snapshot"

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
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
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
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

                val pts = forecast.historyPoints
                if (pts.isEmpty()) return@Canvas

                val historyW = plotW * 0.72f
                val projStartX = padLeft + historyW
                val projEndX = padLeft + plotW

                val expectedNow = forecast.expectedUsedNow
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
                val projVal = forecast.projectedUsedAtReset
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
