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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.CornerRadius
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
import com.local.geminiusage.data.QuotaDisplayMode
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.data.WidgetAccentPalette
import com.local.geminiusage.data.WidgetBorderStyle
import com.local.geminiusage.data.WidgetDensity
import com.local.geminiusage.data.WidgetFontScale
import com.local.geminiusage.data.WidgetGaugeVisual
import com.local.geminiusage.data.WidgetStyleConfig
import com.local.geminiusage.data.WidgetStylePresets
import com.local.geminiusage.data.WidgetTapAction
import com.local.geminiusage.data.WidgetThemeStyle
import com.local.geminiusage.data.WidgetWindowFilter
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Interactive Widget Customizer with one-tap presets, live previews across all 10 templates,
 * 8 color palettes, header/title/refresh toggles, font scale, density, and border styles.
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
    var isSaving by remember { mutableStateOf(false) }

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
                    IconButton(onClick = onCancel, enabled = !isSaving) {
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
                    Button(
                        enabled = !isSaving,
                        onClick = {
                            if (!isSaving) {
                                isSaving = true
                                onSave(config)
                            }
                        }
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isSaving) "Saving…" else confirmLabel)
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

                // 0. One-Tap Style Presets
                ConfigSectionCard(title = "Quick Presets") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WidgetStylePresets.ALL.forEach { preset ->
                            AssistChip(
                                onClick = { config = preset.config },
                                label = { Text(preset.name) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            )
                        }
                    }
                }

                // 1. Gauge Visual Template (10 Templates)
                ConfigSectionCard(title = "Widget Template") {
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

                // 4. Theme, Surface & Border
                ConfigSectionCard(title = "Theme, Surface & Border") {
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

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Border Style",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WidgetBorderStyle.entries.forEach { border ->
                            FilterChip(
                                selected = config.borderStyle == border,
                                onClick = { config = config.copy(borderStyle = border) },
                                label = { Text(border.label) }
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

                // 5. Color Palette (8 Palettes)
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

                // 6. Typography & Spacing Density
                ConfigSectionCard(title = "Typography & Density") {
                    Text(
                        text = "Text Size",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WidgetFontScale.entries.forEach { scale ->
                            FilterChip(
                                selected = config.fontScale == scale,
                                onClick = { config = config.copy(fontScale = scale) },
                                label = { Text(scale.label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Padding Density",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WidgetDensity.entries.forEach { density ->
                            FilterChip(
                                selected = config.density == density,
                                onClick = { config = config.copy(density = density) },
                                label = { Text(density.label) }
                            )
                        }
                    }
                }

                // 7. Header, Details & Tap Behavior
                ConfigSectionCard(title = "Header, Details & Tap Action") {
                    ToggleSettingRow(
                        label = "Show Top Header Row",
                        checked = config.showHeader,
                        onCheckedChange = { config = config.copy(showHeader = it) }
                    )
                    if (config.showHeader) {
                        OutlinedTextField(
                            value = config.customTitle,
                            onValueChange = { config = config.copy(customTitle = it.take(28)) },
                            label = { Text("Custom Title (optional)") },
                            placeholder = { Text("Gemini Quota") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ToggleSettingRow(
                        label = "Show Refresh Icon",
                        checked = config.showRefreshButton,
                        onCheckedChange = { config = config.copy(showRefreshButton = it) }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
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
        WidgetAccentPalette.MATERIAL_EXPRESSIVE -> Color(0xFFC2C1FF) to Color(0xFFF3B3D2)
        WidgetAccentPalette.TRAFFIC_LIGHT -> Color(0xFF4CAF50) to Color(0xFF66BB6A)
        WidgetAccentPalette.GEMINI_BLUE -> Color(0xFF8AB4F8) to Color(0xFFC58AF9)
        WidgetAccentPalette.EMERALD_TEAL -> Color(0xFF4DB6AC) to Color(0xFF81C995)
        WidgetAccentPalette.MONOCHROME -> Color(0xFFE2E8F0) to Color(0xFFCBD5E1)
        WidgetAccentPalette.WARM_AMBER -> Color(0xFFFFB74D) to Color(0xFFFFD54F)
        WidgetAccentPalette.SUNSET_CORAL -> Color(0xFFFF8A80) to Color(0xFFFFAB91)
        WidgetAccentPalette.NORD_FROST -> Color(0xFF88C0D0) to Color(0xFF81A1C1)
        WidgetAccentPalette.TERMINAL_GREEN -> Color(0xFF00E676) to Color(0xFF69F0AE)
    }

    val isTransparentStrip = config.gaugeVisual == WidgetGaugeVisual.MINIMAL_TEXT_STRIP
    val alpha = (config.backgroundAlphaPercent / 100f).coerceIn(0.2f, 1f)
    val cardBg = if (isTransparentStrip) {
        Color.Transparent
    } else {
        when (config.themeStyle) {
            WidgetThemeStyle.OLED_DARK -> Color.Black.copy(alpha = alpha)
            WidgetThemeStyle.HIGH_CONTRAST -> Color(0xFF0F172A).copy(alpha = alpha)
            WidgetThemeStyle.TRANSLUCENT -> Color(0xFF101318).copy(alpha = (alpha * 0.68f).coerceIn(0.18f, 0.85f))
            WidgetThemeStyle.DYNAMIC -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha)
        }
    }
    val textPrimary = when {
        isTransparentStrip -> Color.White
        config.themeStyle == WidgetThemeStyle.DYNAMIC -> MaterialTheme.colorScheme.onSurface
        else -> Color(0xFFF8FAFC)
    }
    val textMuted = when {
        isTransparentStrip -> Color.White.copy(alpha = 0.78f)
        config.themeStyle == WidgetThemeStyle.DYNAMIC -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> Color(0xFF94A3B8)
    }
    val tileBg = when (config.themeStyle) {
        WidgetThemeStyle.OLED_DARK -> Color(0xFF14171C)
        WidgetThemeStyle.DYNAMIC -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
        else -> Color.White.copy(alpha = 0.09f)
    }
    val borderColor = if (isTransparentStrip) {
        Color.Transparent
    } else {
        when (config.borderStyle) {
            WidgetBorderStyle.NONE -> Color.Transparent
            WidgetBorderStyle.SUBTLE -> Color.White.copy(alpha = 0.22f)
            WidgetBorderStyle.ACCENT -> sessionColor.copy(alpha = 0.85f)
        }
    }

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
                    text = "Live Preview · ${config.gaugeVisual.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }

            val shape = RoundedCornerShape(config.cornerRadiusDp.dp)
            val padDp = (12 + config.density.padDeltaDp).coerceAtLeast(6).dp
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(cardBg)
                    .then(
                        if (borderColor != Color.Transparent) {
                            Modifier.border(1.5.dp, borderColor, shape)
                        } else Modifier
                    )
                    .padding(padDp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (config.showHeader && !isTransparentStrip) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = config.resolvedTitle("Gemini Quota"),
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
                    }

                    when (config.gaugeVisual) {
                        WidgetGaugeVisual.SPARKLINE_CARD -> {
                            PreviewSparklineChart(accent = sessionColor, muted = textMuted, tileBg = tileBg)
                        }
                        WidgetGaugeVisual.DAILY_BURN_BARS -> {
                            PreviewDailyBarsChart(accent = weeklyColor, muted = textMuted, tileBg = tileBg)
                        }
                        WidgetGaugeVisual.PACE_SPEEDOMETER -> {
                            PreviewPaceSpeedometer(accent = sessionColor, muted = textMuted, tileBg = tileBg)
                        }
                        WidgetGaugeVisual.SEGMENTED_BATTERY -> {
                            PreviewSegmentedMeter(
                                sessionFrac = config.progressFraction(sessionRem),
                                weeklyFrac = config.progressFraction(weeklyRem),
                                sessionLabel = config.formatPercentValue(sessionRem, false),
                                weeklyLabel = config.formatPercentValue(weeklyRem, false),
                                sColor = sessionColor,
                                wColor = weeklyColor,
                                muted = textMuted,
                                tileBg = tileBg
                            )
                        }
                        WidgetGaugeVisual.HERO_COUNTDOWN -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = config.formatPercentValue(sessionRem, false),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = sessionColor
                                )
                                if (config.showResetTimers) {
                                    Text(
                                        text = "↻ 3h 40m",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = textPrimary
                                    )
                                }
                                Text(
                                    text = "Weekly ${config.formatPercentValue(weeklyRem, false)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = textMuted
                                )
                            }
                        }
                        WidgetGaugeVisual.RING_FORECAST_SPLIT -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(modifier = Modifier.size(54.dp), contentAlignment = Alignment.Center) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val st = 5.dp.toPx()
                                        drawArc(Color.White.copy(alpha = 0.16f), -90f, 360f, false, style = Stroke(st, cap = StrokeCap.Round))
                                        drawArc(sessionColor, -90f, config.progressFraction(sessionRem) * 360f, false, style = Stroke(st, cap = StrokeCap.Round))
                                        val inset = st + 4.dp.toPx()
                                        val innerSize = Size(size.width - inset * 2, size.height - inset * 2)
                                        drawArc(Color.White.copy(alpha = 0.14f), -90f, 360f, false, topLeft = Offset(inset, inset), size = innerSize, style = Stroke(st, cap = StrokeCap.Round))
                                        drawArc(weeklyColor, -90f, config.progressFraction(weeklyRem) * 360f, false, topLeft = Offset(inset, inset), size = innerSize, style = Stroke(st, cap = StrokeCap.Round))
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "S ${config.formatPercentValue(sessionRem, false)} · W ${config.formatPercentValue(weeklyRem, false)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = textPrimary
                                    )
                                    Text(
                                        text = "On track to last until reset",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = sessionColor
                                    )
                                    Text(
                                        text = "Burn 6.2%/h · Safe 20%/h",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = textMuted
                                    )
                                }
                            }
                        }
                        WidgetGaugeVisual.WEEKLY_HEAT_STRIP -> {
                            PreviewHeatStrip(accent = weeklyColor, muted = textMuted, tileBg = tileBg)
                        }
                        WidgetGaugeVisual.MINIMAL_TEXT_STRIP -> {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "S ${config.formatPercentValue(sessionRem, false)} · W ${config.formatPercentValue(weeklyRem, false)}${if (config.showResetTimers) " · ↻ 3h 40m" else ""}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = sessionColor
                                )
                            }
                        }
                        else -> {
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
                        }
                    }

                    if (config.showForecastFooter && !isTransparentStrip &&
                        config.gaugeVisual != WidgetGaugeVisual.HERO_COUNTDOWN &&
                        config.gaugeVisual != WidgetGaugeVisual.RING_FORECAST_SPLIT
                    ) {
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
private fun PreviewSegmentedMeter(
    sessionFrac: Float,
    weeklyFrac: Float,
    sessionLabel: String,
    weeklyLabel: String,
    sColor: Color,
    wColor: Color,
    muted: Color,
    tileBg: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tileBg)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PreviewSegmentRow("Session", sessionLabel, sessionFrac, sColor, muted)
        PreviewSegmentRow("Weekly", weeklyLabel, weeklyFrac, wColor, muted)
    }
}

@Composable
private fun PreviewSegmentRow(label: String, valText: String, frac: Float, color: Color, muted: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = muted)
            Text(valText, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = color)
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(9.dp)) {
            val count = 10
            val gap = 4.dp.toPx()
            val w = (size.width - gap * (count - 1)) / count
            val filled = (frac * count).roundToInt()
            for (i in 0 until count) {
                drawRoundRect(
                    color = if (i < filled) color else Color.White.copy(alpha = 0.16f),
                    topLeft = Offset(i * (w + gap), 0f),
                    size = Size(w, size.height),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun PreviewHeatStrip(accent: Color, muted: Color, tileBg: Color) {
    val intensities = listOf(0.25f, 0.55f, 0.15f, 0.85f, 0.45f, 0.70f, 0.40f)
    val days = listOf("M", "T", "W", "T", "F", "S", "S")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tileBg)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        intensities.forEachIndexed { idx, level ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accent.copy(alpha = level))
                )
                Text(days[idx], style = MaterialTheme.typography.labelSmall, color = muted)
            }
        }
    }
}

@Composable
private fun PreviewSparklineChart(accent: Color, muted: Color, tileBg: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tileBg)
            .padding(10.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(54.dp)) {
            val pts = listOf(0.85f, 0.78f, 0.72f, 0.65f, 0.56f, 0.44f)
            val histW = size.width * 0.7f
            val path = Path()
            pts.forEachIndexed { i, yFrac ->
                val x = (i.toFloat() / (pts.size - 1)) * histW
                val y = size.height * yFrac
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = accent, style = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            val lastX = histW
            val lastY = size.height * pts.last()
            drawLine(
                color = muted,
                start = Offset(lastX, lastY),
                end = Offset(size.width, size.height * 0.2f),
                strokeWidth = 3f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            )
            drawCircle(accent, radius = 5f, center = Offset(lastX, lastY))
        }
    }
}

@Composable
private fun PreviewDailyBarsChart(accent: Color, muted: Color, tileBg: Color) {
    val heights = listOf(0.35f, 0.55f, 0.25f, 0.72f, 0.48f, 0.62f, 0.40f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tileBg)
            .padding(10.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(54.dp)) {
            val budgetY = size.height * 0.45f
            drawLine(
                color = muted.copy(alpha = 0.5f),
                start = Offset(0f, budgetY),
                end = Offset(size.width, budgetY),
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            )
            val gap = size.width / heights.size
            val barW = gap * 0.55f
            heights.forEachIndexed { idx, frac ->
                val barH = size.height * frac
                val left = idx * gap + (gap - barW) / 2f
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(left, size.height - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }
        }
    }
}

@Composable
private fun PreviewPaceSpeedometer(accent: Color, muted: Color, tileBg: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tileBg)
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(width = 140.dp, height = 64.dp)) {
            val stroke = 10.dp.toPx()
            val arcRect = Size(size.width - stroke * 2, (size.height - stroke) * 2)
            drawArc(
                color = muted.copy(alpha = 0.25f),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(stroke, stroke / 2f),
                size = arcRect,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = accent,
                startAngle = 180f,
                sweepAngle = 115f,
                useCenter = false,
                topLeft = Offset(stroke, stroke / 2f),
                size = arcRect,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
            val cx = size.width / 2f
            val cy = size.height - stroke * 0.5f
            val r = (size.width / 2f) - stroke * 1.4f
            val rad = Math.toRadians(295.0)
            drawLine(
                color = accent,
                start = Offset(cx, cy),
                end = Offset(cx + (cos(rad) * r).toFloat(), cy + (sin(rad) * r).toFloat()),
                strokeWidth = 4f,
                cap = StrokeCap.Round
            )
            drawCircle(color = accent, radius = 6f, center = Offset(cx, cy))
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
