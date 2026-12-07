package com.local.geminiusage.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.local.geminiusage.data.QuotaDisplayMode
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.data.WidgetAccentPalette
import com.local.geminiusage.data.WidgetGaugeVisual
import com.local.geminiusage.data.WidgetStyleConfig
import com.local.geminiusage.data.WidgetTapAction
import com.local.geminiusage.data.WidgetThemeStyle
import com.local.geminiusage.data.WidgetWindowFilter
import kotlin.math.roundToInt

/**
 * Interactive Widget Customizer with a live preview card.
 * Used both by [com.local.geminiusage.widget.WidgetConfigActivity] (per-widget setup/reconfigure)
 * and from the in-app Settings tab (global widget defaults).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WidgetStudioScreen(
    title: String,
    subtitle: String,
    initialConfig: WidgetStyleConfig,
    snapshot: UsageSnapshot,
    confirmLabel: String,
    onSave: (WidgetStyleConfig) -> Unit,
    onCancel: () -> Unit
) {
    var config by remember(initialConfig) { mutableStateOf(initialConfig) }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header
            Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(onClick = { onSave(config) }) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(confirmLabel)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Live Wallpaper + Widget Preview
                LiveWidgetPreviewBox(config = config, snapshot = snapshot)

                // 1. Gauge Visual Style
                ConfigSectionCard(title = "Gauge Visual") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WidgetGaugeVisual.entries.forEach { option ->
                            FilterChip(
                                selected = config.gaugeVisual == option,
                                onClick = { config = config.copy(gaugeVisual = option) },
                                label = { Text(option.label) }
                            )
                        }
                    }
                }

                // 2. Window Layout & Alignment
                ConfigSectionCard(title = "Quotas & Alignment") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WidgetWindowFilter.entries.forEach { option ->
                            FilterChip(
                                selected = config.windowFilter == option,
                                onClick = { config = config.copy(windowFilter = option) },
                                label = { Text(option.label) }
                            )
                        }
                    }
                }

                // 3. Percentage Mode (Remaining vs Used)
                ConfigSectionCard(title = "Percentage Metric") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QuotaDisplayMode.entries.forEach { mode ->
                            FilterChip(
                                selected = config.displayMode == mode,
                                onClick = { config = config.copy(displayMode = mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                }

                // 4. Theme & Surface
                ConfigSectionCard(title = "Theme & Surface") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WidgetThemeStyle.entries.forEach { theme ->
                            FilterChip(
                                selected = config.themeStyle == theme,
                                onClick = { config = config.copy(themeStyle = theme) },
                                label = { Text(theme.label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Background Opacity: ${config.backgroundAlphaPercent}%",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = config.backgroundAlphaPercent.toFloat(),
                        onValueChange = { config = config.copy(backgroundAlphaPercent = it.roundToInt()) },
                        valueRange = 20f..100f
                    )

                    Text(
                        text = "Corner Radius: ${config.cornerRadiusDp} dp",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = config.cornerRadiusDp.toFloat(),
                        onValueChange = { config = config.copy(cornerRadiusDp = it.roundToInt()) },
                        valueRange = 8f..32f
                    )
                }

                // 5. Color Palette
                ConfigSectionCard(title = "Color Palette") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WidgetAccentPalette.entries.forEach { palette ->
                            FilterChip(
                                selected = config.accentPalette == palette,
                                onClick = { config = config.copy(accentPalette = palette) },
                                label = { Text(palette.label) }
                            )
                        }
                    }
                }

                // 6. Information Toggles & Tap Behavior
                ConfigSectionCard(title = "Details & Tap Action") {
                    ToggleSettingRow(
                        label = "Show Reset Countdown Timers",
                        checked = config.showResetTimers,
                        onCheckedChange = { config = config.copy(showResetTimers = it) }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ToggleSettingRow(
                        label = "Show Forecast / Burn-Rate Footer",
                        checked = config.showForecastFooter,
                        onCheckedChange = { config = config.copy(showForecastFooter = it) }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ToggleSettingRow(
                        label = "Show 'Updated Xm ago' Timestamp",
                        checked = config.showHeaderTimestamp,
                        onCheckedChange = { config = config.copy(showHeaderTimestamp = it) }
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "When tapping the widget body:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WidgetTapAction.entries.forEach { tap ->
                            FilterChip(
                                selected = config.tapAction == tap,
                                onClick = { config = config.copy(tapAction = tap) },
                                label = { Text(tap.label) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfigSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            content()
        }
    }
}

@Composable
private fun ToggleSettingRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun LiveWidgetPreviewBox(
    config: WidgetStyleConfig,
    snapshot: UsageSnapshot
) {
    val sessionRem = snapshot.sessionRemainingPercent ?: 78
    val weeklyRem = snapshot.weeklyRemainingPercent ?: 64

    val (sessionColor, weeklyColor) = when (config.accentPalette) {
        WidgetAccentPalette.TRAFFIC_LIGHT -> Color(0xFF4CAF50) to Color(0xFF66BB6A)
        WidgetAccentPalette.GEMINI_BLUE -> Color(0xFF8AB4F8) to Color(0xFFC58AF9)
        WidgetAccentPalette.EMERALD_TEAL -> Color(0xFF4DB6AC) to Color(0xFF81C995)
        WidgetAccentPalette.MONOCHROME -> Color(0xFFE2E8F0) to Color(0xFFCBD5E1)
    }

    val alpha = (config.backgroundAlphaPercent / 100f).coerceIn(0.2f, 1f)
    val cardBg = when (config.themeStyle) {
        WidgetThemeStyle.OLED_DARK -> Color.Black.copy(alpha = alpha)
        WidgetThemeStyle.HIGH_CONTRAST -> Color(0xFF0F172A).copy(alpha = alpha)
        WidgetThemeStyle.TRANSLUCENT -> Color(0xFF101318).copy(alpha = (alpha * 0.68f).coerceIn(0.18f, 0.85f))
        WidgetThemeStyle.DYNAMIC -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha)
    }
    val textPrimary = when (config.themeStyle) {
        WidgetThemeStyle.DYNAMIC -> MaterialTheme.colorScheme.onSurface
        else -> Color(0xFFF8FAFC)
    }
    val textMuted = when (config.themeStyle) {
        WidgetThemeStyle.DYNAMIC -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> Color(0xFF94A3B8)
    }
    val tileBg = when (config.themeStyle) {
        WidgetThemeStyle.OLED_DARK -> Color(0xFF14171C)
        WidgetThemeStyle.DYNAMIC -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
        else -> Color.White.copy(alpha = 0.09f)
    }

    // Simulated home-screen wallpaper backdrop so translucent / OLED / radius settings are obvious
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF1E3A8A), Color(0xFF312E81), Color(0xFF0F172A))
                )
            )
            .padding(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Default.Palette,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Live Home-Screen Preview",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }

            val shape = RoundedCornerShape(config.cornerRadiusDp.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(cardBg)
                    .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Gemini Quota",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = textPrimary
                        )
                        if (config.showHeaderTimestamp) {
                            Text(
                                text = "Just now",
                                style = MaterialTheme.typography.labelSmall,
                                color = textMuted
                            )
                        }
                    }

                    val showSession = config.windowFilter != WidgetWindowFilter.WEEKLY_ONLY
                    val showWeekly = config.windowFilter != WidgetWindowFilter.SESSION_ONLY

                    if (config.windowFilter == WidgetWindowFilter.BOTH_STACKED) {
                        PreviewQuotaTile(
                            label = "Session",
                            rem = sessionRem,
                            accent = sessionColor,
                            tileBg = tileBg,
                            textMuted = textMuted,
                            reset = "↻ 3h 40m",
                            config = config
                        )
                        PreviewQuotaTile(
                            label = "Weekly",
                            rem = weeklyRem,
                            accent = weeklyColor,
                            tileBg = tileBg,
                            textMuted = textMuted,
                            reset = "↻ Thu 9:00 AM",
                            config = config
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (showSession) {
                                PreviewQuotaTile(
                                    label = "Session",
                                    rem = sessionRem,
                                    accent = sessionColor,
                                    tileBg = tileBg,
                                    textMuted = textMuted,
                                    reset = "↻ 3h 40m",
                                    config = config,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (showWeekly) {
                                PreviewQuotaTile(
                                    label = "Weekly",
                                    rem = weeklyRem,
                                    accent = weeklyColor,
                                    tileBg = tileBg,
                                    textMuted = textMuted,
                                    reset = "↻ Thu 9:00 AM",
                                    config = config,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    if (config.showForecastFooter) {
                        Text(
                            text = "Session · On track to last until reset",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = sessionColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewQuotaTile(
    label: String,
    rem: Int,
    accent: Color,
    tileBg: Color,
    textMuted: Color,
    reset: String,
    config: WidgetStyleConfig,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(tileBg)
            .padding(9.dp)
    ) {
        if (config.gaugeVisual == WidgetGaugeVisual.CIRCULAR_RINGS) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val st = 4.dp.toPx()
                        drawArc(Color.White.copy(alpha = 0.16f), -90f, 360f, false, style = Stroke(st, cap = StrokeCap.Round))
                        drawArc(accent, -90f, config.progressFraction(rem) * 360f, false, style = Stroke(st, cap = StrokeCap.Round))
                    }
                    Text(
                        text = config.formatPercentValue(rem, false),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
                Column {
                    Text(text = label, style = MaterialTheme.typography.labelSmall, color = textMuted)
                    if (config.showResetTimers) {
                        Text(text = reset, style = MaterialTheme.typography.labelSmall, color = textMuted)
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = label, style = MaterialTheme.typography.labelSmall, color = textMuted)
                    Text(
                        text = config.formatPercentValue(rem, false),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
                LinearProgressIndicator(
                    progress = { config.progressFraction(rem) },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                    color = accent,
                    trackColor = Color.White.copy(alpha = 0.16f)
                )
                if (config.showResetTimers) {
                    Text(text = reset, style = MaterialTheme.typography.labelSmall, color = textMuted)
                }
            }
        }
    }
}
