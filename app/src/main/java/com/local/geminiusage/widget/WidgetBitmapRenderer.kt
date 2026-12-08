package com.local.geminiusage.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.local.geminiusage.data.WindowForecast
import kotlin.math.max
import kotlin.math.min

/**
 * Renders crisp, anti-aliased Canvas graphics (Circular Ring Gauges, Concentric Dual Rings,
 * and Burn-Rate Sparkline Charts) into lightweight Bitmaps for Jetpack Glance RemoteViews.
 */
object WidgetBitmapRenderer {

    fun renderCircularRing(
        progressFraction: Float,
        centerText: String,
        subText: String?,
        ringColorArgb: Int,
        trackColorArgb: Int,
        textColorArgb: Int,
        subTextColorArgb: Int,
        sizePx: Int = 180
    ): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val stroke = sizePx * 0.105f
        val pad = stroke * 0.75f
        val oval = RectF(pad, pad, sizePx - pad, sizePx - pad)

        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
        }

        // Background track
        arcPaint.color = trackColorArgb
        canvas.drawArc(oval, -90f, 360f, false, arcPaint)

        // Foreground progress
        val clamped = progressFraction.coerceIn(0f, 1f)
        if (clamped > 0.005f) {
            arcPaint.color = ringColorArgb
            canvas.drawArc(oval, -90f, clamped * 360f, false, arcPaint)
        }

        // Center percentage text
        val mainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColorArgb
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = if (subText.isNullOrBlank()) sizePx * 0.25f else sizePx * 0.22f
        }

        if (subText.isNullOrBlank()) {
            val yOffset = (mainPaint.descent() + mainPaint.ascent()) / 2f
            canvas.drawText(centerText, sizePx / 2f, sizePx / 2f - yOffset, mainPaint)
        } else {
            canvas.drawText(centerText, sizePx / 2f, sizePx * 0.49f, mainPaint)
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = subTextColorArgb
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                textSize = sizePx * 0.125f
            }
            canvas.drawText(subText, sizePx / 2f, sizePx * 0.66f, subPaint)
        }

        return bmp
    }

    /**
     * Renders concentric outer (Session) + inner (Weekly) rings for ultra-compact 2x1 / 1x1 widgets.
     * Optionally draws a crisp center percentage label (used by the 1x1 Micro-Badge widget).
     */
    fun renderConcentricDualRings(
        outerFraction: Float,
        innerFraction: Float,
        outerColorArgb: Int,
        innerColorArgb: Int,
        trackColorArgb: Int,
        centerText: String? = null,
        centerTextColorArgb: Int = outerColorArgb,
        sizePx: Int = 148
    ): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val hasCenter = !centerText.isNullOrBlank()
        val stroke = if (hasCenter) sizePx * 0.095f else sizePx * 0.115f
        val gap = stroke * 0.32f

        val outerPad = stroke * 0.68f
        val outerRect = RectF(outerPad, outerPad, sizePx - outerPad, sizePx - outerPad)

        val innerPad = outerPad + stroke + gap
        val innerRect = RectF(innerPad, innerPad, sizePx - innerPad, sizePx - innerPad)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
        }

        paint.color = trackColorArgb
        canvas.drawArc(outerRect, -90f, 360f, false, paint)
        canvas.drawArc(innerRect, -90f, 360f, false, paint)

        val oClamped = outerFraction.coerceIn(0f, 1f)
        if (oClamped > 0.005f) {
            paint.color = outerColorArgb
            canvas.drawArc(outerRect, -90f, oClamped * 360f, false, paint)
        }

        val iClamped = innerFraction.coerceIn(0f, 1f)
        if (iClamped > 0.005f) {
            paint.color = innerColorArgb
            canvas.drawArc(innerRect, -90f, iClamped * 360f, false, paint)
        }

        if (!centerText.isNullOrBlank()) {
            val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = centerTextColorArgb
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textSize = if (centerText.length >= 4) sizePx * 0.175f else sizePx * 0.205f
            }
            val yOffset = (txtPaint.descent() + txtPaint.ascent()) / 2f
            canvas.drawText(centerText, sizePx / 2f, sizePx / 2f - yOffset, txtPaint)
        }

        return bmp
    }

    /**
     * Renders the historical usage curve + dashed projection to reset for Sparkline widgets.
     */
    fun renderSparkline(
        forecast: WindowForecast,
        lineColorArgb: Int,
        guideColorArgb: Int,
        widthPx: Int = 440,
        heightPx: Int = 128
    ): Bitmap {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val padX = widthPx * 0.03f
        val padY = heightPx * 0.11f
        val plotW = widthPx - padX * 2f
        val plotH = heightPx - padY * 2f
        if (plotW <= 4f || plotH <= 4f) return bmp

        fun yFor(usedPct: Double): Float {
            val c = usedPct.coerceIn(0.0, 100.0).toFloat()
            return padY + plotH * (1f - c / 100f)
        }

        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = guideColorArgb
            style = Paint.Style.STROKE
            strokeWidth = 2f
            pathEffect = DashPathEffect(floatArrayOf(7f, 7f), 0f)
        }
        canvas.drawLine(padX, yFor(100.0), padX + plotW, yFor(100.0), guidePaint)
        canvas.drawLine(padX, yFor(50.0), padX + plotW, yFor(50.0), guidePaint)

        val pts = forecast.historyPoints
        if (pts.isEmpty()) return bmp

        val historyW = plotW * 0.72f
        val projStartX = padX + historyW
        val projEndX = padX + plotW

        // Safe linear pace reference line
        forecast.expectedUsedNow?.let { expectedNow ->
            val pacePath = Path().apply {
                moveTo(padX, yFor(0.0))
                lineTo(projStartX, yFor(expectedNow))
                lineTo(projEndX, yFor(100.0))
            }
            val pacePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = guideColorArgb
                style = Paint.Style.STROKE
                strokeWidth = 2.2f
                pathEffect = DashPathEffect(floatArrayOf(4f, 8f), 0f)
            }
            canvas.drawPath(pacePath, pacePaint)
        }

        val xs: FloatArray
        val ys: FloatArray
        if (pts.size == 1) {
            xs = floatArrayOf(padX, projStartX)
            ys = floatArrayOf(yFor(pts[0].usedPercent), yFor(pts[0].usedPercent))
        } else {
            val tMin = pts.first().timeMillis
            val tMax = max(pts.last().timeMillis, tMin + 1L)
            xs = FloatArray(pts.size)
            ys = FloatArray(pts.size)
            pts.forEachIndexed { idx, pt ->
                val frac = (pt.timeMillis - tMin).toFloat() / (tMax - tMin).toFloat()
                xs[idx] = padX + frac * historyW
                ys[idx] = yFor(pt.usedPercent)
            }
        }

        // Gradient area fill under curve
        val fillAlphaTop = (lineColorArgb and 0x00FFFFFF) or (0x48 shl 24)
        val fillAlphaBottom = (lineColorArgb and 0x00FFFFFF) or (0x05 shl 24)
        val fillPath = Path().apply {
            moveTo(xs.first(), padY + plotH)
            for (i in xs.indices) lineTo(xs[i], ys[i])
            lineTo(xs.last(), padY + plotH)
            close()
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f,
                padY,
                0f,
                padY + plotH,
                fillAlphaTop,
                fillAlphaBottom,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(fillPath, fillPaint)

        // Solid history curve
        val linePath = Path().apply {
            moveTo(xs.first(), ys.first())
            for (i in 1 until xs.size) lineTo(xs[i], ys[i])
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColorArgb
            style = Paint.Style.STROKE
            strokeWidth = 4.2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(linePath, linePaint)

        // Dashed projection segment
        val lastX = xs.last()
        val lastY = ys.last()
        val lastUsed = pts.last().usedPercent
        val projVal = forecast.projectedUsedAtReset
        val targetPct = min(100.0, max(lastUsed, projVal))
        val targetX = if (projVal > 100.0 && projVal > lastUsed) {
            val fracTo100 = ((100.0 - lastUsed) / (projVal - lastUsed)).toFloat().coerceIn(0.15f, 1f)
            projStartX + fracTo100 * (projEndX - projStartX)
        } else {
            projEndX
        }

        val projPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (lineColorArgb and 0x00FFFFFF) or (0xCC shl 24)
            style = Paint.Style.STROKE
            strokeWidth = 3.8f
            strokeCap = Paint.Cap.ROUND
            pathEffect = DashPathEffect(floatArrayOf(9f, 7f), 0f)
        }
        canvas.drawLine(lastX, lastY, targetX, yFor(targetPct), projPaint)

        // Current reading dot
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColorArgb
            style = Paint.Style.FILL
        }
        canvas.drawCircle(lastX, lastY, 5.5f, dotPaint)

        return bmp
    }

    data class DailyBarBucket(
        val dayShortLabel: String,
        val usedPercent: Double,
        val isToday: Boolean
    )

    /**
     * Renders a 7-column Daily Usage Bar Chart against a horizontal dashed Safe Daily Budget line
     * (default 14.29%/day for a 7-day rolling window).
     */
    fun renderDailyBurnBars(
        buckets: List<DailyBarBucket>,
        dailyBudgetPercent: Double,
        safeBarColorArgb: Int,
        warnBarColorArgb: Int,
        overBarColorArgb: Int,
        trackColorArgb: Int,
        labelColorArgb: Int,
        todayLabelColorArgb: Int,
        widthPx: Int = 460,
        heightPx: Int = 148
    ): Bitmap {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        if (buckets.isEmpty()) return bmp

        val padLeft = widthPx * 0.03f
        val padRight = widthPx * 0.03f
        val padTop = heightPx * 0.14f
        val labelZoneH = heightPx * 0.22f
        val chartBottom = heightPx - labelZoneH
        val chartH = max(12f, chartBottom - padTop)
        val chartW = widthPx - padLeft - padRight

        val budget = if (dailyBudgetPercent > 0.5) dailyBudgetPercent else (100.0 / 7.0)
        val peakVal = buckets.maxOf { it.usedPercent }
        // Scale nicely so 14.3% budget sits near ~48% height unless a heavy day spikes higher
        val maxScale = max(budget * 2.0, min(100.0, peakVal * 1.18))

        fun yFor(pct: Double): Float {
            val frac = (pct / maxScale).coerceIn(0.0, 1.0).toFloat()
            return chartBottom - frac * chartH
        }

        val count = buckets.size
        val slotW = chartW / count.toFloat()
        val barW = slotW * 0.54f
        val cornerR = barW * 0.28f

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = trackColorArgb
            style = Paint.Style.FILL
        }
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val valTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = heightPx * 0.105f
        }
        val dayTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = heightPx * 0.115f
        }

        buckets.forEachIndexed { idx, bucket ->
            val cx = padLeft + slotW * idx + slotW * 0.5f
            val left = cx - barW * 0.5f
            val right = cx + barW * 0.5f

            // Background slot pill
            val trackRect = RectF(left, padTop, right, chartBottom)
            canvas.drawRoundRect(trackRect, cornerR, cornerR, trackPaint)

            // Filled bar
            if (bucket.usedPercent > 0.15) {
                val barTop = min(chartBottom - cornerR * 0.8f, yFor(bucket.usedPercent))
                val barColor = when {
                    bucket.usedPercent >= budget * 1.02 -> overBarColorArgb
                    bucket.usedPercent >= budget * 0.82 -> warnBarColorArgb
                    else -> safeBarColorArgb
                }
                barPaint.color = if (bucket.isToday) barColor else ((barColor and 0x00FFFFFF) or (0xCC shl 24))
                canvas.drawRoundRect(RectF(left, barTop, right, chartBottom), cornerR, cornerR, barPaint)

                val rounded = kotlin.math.round(bucket.usedPercent).toInt()
                if (rounded > 0) {
                    valTextPaint.color = if (bucket.isToday) todayLabelColorArgb else labelColorArgb
                    val textY = max(heightPx * 0.105f, barTop - 4f)
                    canvas.drawText("${rounded}%", cx, textY, valTextPaint)
                }
            }

            // Weekday label underneath
            dayTextPaint.color = if (bucket.isToday) todayLabelColorArgb else labelColorArgb
            dayTextPaint.typeface = Typeface.create(
                Typeface.DEFAULT,
                if (bucket.isToday) Typeface.BOLD else Typeface.NORMAL
            )
            canvas.drawText(bucket.dayShortLabel, cx, heightPx - labelZoneH * 0.22f, dayTextPaint)
        }

        // Horizontal dashed Safe Daily Budget guide line across all 7 columns
        val budgetY = yFor(budget)
        val budgetLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (warnBarColorArgb and 0x00FFFFFF) or (0xCC shl 24)
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
        }
        canvas.drawLine(padLeft, budgetY, padLeft + chartW, budgetY, budgetLinePaint)

        return bmp
    }

    /**
     * Renders a semicircular Pace-ometer Speedometer showing paceDelta (-40% over pace .. 0 .. +40% buffer).
     * Positive delta = right side (safe green buffer); negative delta = left side (burning too fast).
     */
    fun renderPaceSpeedometer(
        paceDeltaPercent: Double?,
        headlineValue: String,
        subLabel: String,
        safeColorArgb: Int,
        warnColorArgb: Int,
        dangerColorArgb: Int,
        needleColorArgb: Int,
        trackColorArgb: Int,
        subTextColorArgb: Int,
        widthPx: Int = 320,
        heightPx: Int = 185
    ): Bitmap {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val cx = widthPx * 0.5f
        val cy = heightPx * 0.77f
        val stroke = widthPx * 0.072f
        val radius = min(widthPx * 0.41f, heightPx * 0.64f)
        val arcRect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)

        val segPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
        }

        // Base track
        segPaint.color = trackColorArgb
        canvas.drawArc(arcRect, 180f, 180f, false, segPaint)

        // Colored zones: Left (Danger: Over Pace), Middle (Warn: Near Pace), Right (Safe: Ahead / Buffer)
        val dimAlpha = 0x99 shl 24
        segPaint.strokeCap = Paint.Cap.BUTT
        segPaint.color = (dangerColorArgb and 0x00FFFFFF) or dimAlpha
        canvas.drawArc(arcRect, 182f, 54f, false, segPaint)

        segPaint.color = (warnColorArgb and 0x00FFFFFF) or dimAlpha
        canvas.drawArc(arcRect, 240f, 60f, false, segPaint)

        segPaint.color = (safeColorArgb and 0x00FFFFFF) or dimAlpha
        canvas.drawArc(arcRect, 304f, 54f, false, segPaint)

        // Center 12-o'clock "On Pace (0%)" tick mark
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = needleColorArgb
            strokeWidth = 3f
            style = Paint.Style.STROKE
        }
        canvas.drawLine(cx, cy - radius - stroke * 0.65f, cx, cy - radius + stroke * 0.65f, tickPaint)

        // Needle pointing along 180..360 degrees for delta in [-35, +35]
        val clampedDelta = (paceDeltaPercent ?: 0.0).coerceIn(-35.0, 35.0)
        val norm = ((clampedDelta + 35.0) / 70.0).toFloat() // 0f (left) .. 0.5f (top) .. 1f (right)
        val angleDeg = 180f + norm * 180f
        val angleRad = Math.toRadians(angleDeg.toDouble())
        val needleLen = radius - stroke * 0.75f
        val tipX = cx + (needleLen * kotlin.math.cos(angleRad)).toFloat()
        val tipY = cy + (needleLen * kotlin.math.sin(angleRad)).toFloat()

        val activeZoneColor = when {
            clampedDelta <= -6.0 -> dangerColorArgb
            clampedDelta < 4.0 -> warnColorArgb
            else -> safeColorArgb
        }

        val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = needleColorArgb
            strokeWidth = max(4f, widthPx * 0.018f)
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }
        canvas.drawLine(cx, cy, tipX, tipY, needlePaint)

        val hubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = activeZoneColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, stroke * 0.42f, hubPaint)

        // Readout below hub
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = activeZoneColor
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = heightPx * 0.145f
        }
        canvas.drawText(headlineValue, cx, cy - radius * 0.25f, valPaint)

        if (subLabel.isNotBlank()) {
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = subTextColorArgb
                textAlign = Paint.Align.CENTER
                textSize = heightPx * 0.10f
            }
            canvas.drawText(subLabel, cx, heightPx * 0.96f, subPaint)
        }

        return bmp
    }

    /**
     * Renders a crisp 10-segment LED / battery meter bar.
     */
    fun renderSegmentedBar(
        fraction: Float,
        fillColorArgb: Int,
        trackColorArgb: Int,
        segments: Int = 10,
        widthPx: Int = 360,
        heightPx: Int = 28
    ): Bitmap {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val clamped = fraction.coerceIn(0f, 1f)
        val segCount = segments.coerceIn(4, 20)
        val gap = widthPx * 0.018f
        val segW = (widthPx - gap * (segCount - 1)) / segCount.toFloat()
        val radius = heightPx * 0.28f
        val filledExact = clamped * segCount

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        for (i in 0 until segCount) {
            val left = i * (segW + gap)
            val rect = RectF(left, 0f, left + segW, heightPx.toFloat())
            paint.color = when {
                i + 1 <= filledExact -> fillColorArgb
                i < filledExact -> {
                    val alpha = (android.graphics.Color.alpha(fillColorArgb) * 0.55f).toInt().coerceIn(40, 255)
                    android.graphics.Color.argb(
                        alpha,
                        android.graphics.Color.red(fillColorArgb),
                        android.graphics.Color.green(fillColorArgb),
                        android.graphics.Color.blue(fillColorArgb)
                    )
                }
                else -> trackColorArgb
            }
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
        return bmp
    }

    /**
     * Renders a 7-day GitHub-style burn intensity heat strip (M..S).
     */
    fun renderWeeklyHeatStrip(
        buckets: List<DailyBarBucket>,
        dailyBudgetPercent: Double,
        activeColorArgb: Int,
        overBudgetColorArgb: Int,
        trackColorArgb: Int,
        labelColorArgb: Int,
        todayLabelColorArgb: Int,
        widthPx: Int = 440,
        heightPx: Int = 88
    ): Bitmap {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val items = if (buckets.isEmpty()) {
            listOf("M", "T", "W", "T", "F", "S", "S").mapIndexed { idx, lbl ->
                DailyBarBucket(lbl, 0.0, idx == 6)
            }
        } else {
            buckets.takeLast(7)
        }

        val count = items.size
        val gap = widthPx * 0.025f
        val cellW = (widthPx - gap * (count - 1)) / count.toFloat()
        val labelH = heightPx * 0.28f
        val squareH = (heightPx - labelH - 6f).coerceAtLeast(16f)
        val corner = min(cellW, squareH) * 0.22f
        val safeCap = max(5.0, dailyBudgetPercent)

        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = labelH * 0.80f
        }

        items.forEachIndexed { idx, bucket ->
            val left = idx * (cellW + gap)
            val rect = RectF(left, 2f, left + cellW, 2f + squareH)

            val used = bucket.usedPercent.coerceAtLeast(0.0)
            cellPaint.color = if (used < 0.3) {
                trackColorArgb
            } else {
                val ratio = (used / safeCap).coerceIn(0.18, 1.5)
                val baseColor = if (used > safeCap * 1.05) overBudgetColorArgb else activeColorArgb
                val alphaFrac = (0.28 + 0.72 * min(1.0, ratio)).toFloat()
                android.graphics.Color.argb(
                    (255 * alphaFrac).toInt().coerceIn(50, 255),
                    android.graphics.Color.red(baseColor),
                    android.graphics.Color.green(baseColor),
                    android.graphics.Color.blue(baseColor)
                )
            }
            canvas.drawRoundRect(rect, corner, corner, cellPaint)

            txtPaint.color = if (bucket.isToday) todayLabelColorArgb else labelColorArgb
            txtPaint.typeface = Typeface.create(
                Typeface.DEFAULT,
                if (bucket.isToday) Typeface.BOLD else Typeface.NORMAL
            )
            val label = bucket.dayShortLabel.take(2)
            canvas.drawText(label, left + cellW / 2f, heightPx - 4f, txtPaint)
        }

        return bmp
    }
}
