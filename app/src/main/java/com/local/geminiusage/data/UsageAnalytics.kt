package com.local.geminiusage.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * On-device burn-rate statistics, rolling 24h budget warnings, and Bayesian usage forecasting.
 * Ported from remtromol/ai-usage-kde-widget (analytics.py) with zero external dependencies.
 */
object UsageAnalytics {

    private const val MAX_SERIES_POINTS = 36
    private const val PRIOR_WEIGHT_DAYS = 1.5
    private const val HOUR_MS = 3_600_000.0
    private const val DAY_MS = 86_400_000.0

    fun compute(
        kind: WindowKind,
        remainingPercent: Int,
        resetsAtMillis: Long?,
        samples: List<UsageSample>,
        nowMillis: Long = System.currentTimeMillis()
    ): WindowForecast {
        val used = (100.0 - remainingPercent.coerceIn(0, 100)).coerceIn(0.0, 100.0)
        val remaining = (100.0 - used).coerceIn(0.0, 100.0)
        val lengthHours = kind.defaultLengthHours
        val isLongWindow = lengthHours > 24.0

        val hoursUntilReset = resetsAtMillis
            ?.let { (it - nowMillis) / HOUR_MS }
            ?.takeIf { it > 0.0 }

        val elapsedHours = hoursUntilReset
            ?.let { lengthHours - it }
            ?.takeIf { it > 0.0 }

        var expectedUsedNow: Double? = null
        var paceDelta: Double? = null
        if (elapsedHours != null && lengthHours > 0.0) {
            expectedUsedNow = (100.0 * (elapsedHours / lengthHours)).coerceIn(0.0, 100.0)
            paceDelta = expectedUsedNow - used
        }

        val cycleSamples = currentCycleSamples(samples, resetsAtMillis)

        var usedLast24h: Double? = null
        var dailyBudgetPerDay: Double? = null
        var dailyBudgetMode: String? = null
        var dailyWarningLevel = DailyWarningLevel.OK
        var burnRatePerDay: Double? = null
        val burnRate: Double
        val safePace: Double?
        val projectedUsedAtReset: Double

        var hoursToExhaustion: Double? = null
        var estimatedExhaustionAtMillis: Long? = null
        var exhaustsBeforeReset = false
        var sigmaTotal = 0.0
        val probability: Int
        val riskLevel: RiskLevel

        if (isLongWindow) {
            val totalDays = max(1.0, lengthHours / 24.0)
            val baseDailyBudget = 100.0 / totalDays
            val elapsedDays = elapsedHours?.div(24.0)
            val remainingDays = hoursUntilReset?.div(24.0)

            val (used24, activeStartMs) = rolling24hUsage(cycleSamples, used, nowMillis, elapsedHours)
            usedLast24h = used24

            if (elapsedHours == null || elapsedHours < 24.0) {
                dailyBudgetMode = "fixed"
                dailyBudgetPerDay = baseDailyBudget
            } else {
                dailyBudgetMode = "dynamic"
                dailyBudgetPerDay = if (hoursUntilReset != null && hoursUntilReset > 0.0) {
                    if (used24 >= 0.05 && resetsAtMillis != null) {
                        val daysAtStart = max(1.0, (resetsAtMillis - activeStartMs) / DAY_MS)
                        val poolAtStart = min(100.0, remaining + used24)
                        poolAtStart / daysAtStart
                    } else {
                        remaining / max(1.0, hoursUntilReset / 24.0)
                    }
                } else {
                    baseDailyBudget
                }
            }

            dailyWarningLevel = when {
                used >= 100.0 -> DailyWarningLevel.DEPLETED
                dailyBudgetPerDay > 0.0 && used24 >= dailyBudgetPerDay - 1e-6 -> DailyWarningLevel.EXCEEDED
                dailyBudgetPerDay > 0.0 && used24 >= 0.85 * dailyBudgetPerDay && used24 >= 5.0 ->
                    DailyWarningLevel.APPROACHING
                else -> DailyWarningLevel.OK
            }

            val (priorMean, priorStd) = priorCycleDailyRates(samples, cycleSamples, totalDays)
            val dEff = max(1.0, elapsedDays ?: 1.0)

            burnRatePerDay = if (used <= 0.05) {
                val dObs = elapsedDays ?: 1.0
                if (priorMean != null && priorMean > 0.1) {
                    (PRIOR_WEIGHT_DAYS * priorMean) / (dObs + PRIOR_WEIGHT_DAYS)
                } else {
                    0.0
                }
            } else {
                val cycleDayRate = used / dEff
                val obsDayRate = if (elapsedDays != null && elapsedDays >= 1.25) {
                    val recentW = min(0.35, (elapsedDays - 1.0) * 0.20)
                    (1.0 - recentW) * cycleDayRate + recentW * used24
                } else {
                    cycleDayRate
                }
                if (priorMean != null) {
                    (dEff * obsDayRate + PRIOR_WEIGHT_DAYS * priorMean) / (dEff + PRIOR_WEIGHT_DAYS)
                } else {
                    obsDayRate
                }
            }

            burnRate = burnRatePerDay / 24.0
            safePace = if (hoursUntilReset != null && hoursUntilReset > 0.0) {
                remaining / hoursUntilReset
            } else null

            val remEffDays = if (elapsedDays != null && elapsedDays < 1.0) {
                max(0.0, totalDays - dEff)
            } else {
                remainingDays ?: 0.0
            }
            projectedUsedAtReset = used + burnRatePerDay * remEffDays

            if (used >= 100.0) {
                hoursToExhaustion = 0.0
                estimatedExhaustionAtMillis = nowMillis
                exhaustsBeforeReset = true
            } else if (burnRatePerDay > 0.1) {
                val restOffsetDays = if (remainingDays != null) max(0.0, remainingDays - remEffDays) else 0.0
                val daysToExhaust = restOffsetDays + (remaining / burnRatePerDay)
                hoursToExhaustion = daysToExhaust * 24.0
                if (hoursUntilReset != null) {
                    exhaustsBeforeReset = hoursToExhaustion < hoursUntilReset
                    if (hoursToExhaustion <= hoursUntilReset * 2.0) {
                        estimatedExhaustionAtMillis = nowMillis + (hoursToExhaustion * HOUR_MS).toLong()
                    }
                } else {
                    estimatedExhaustionAtMillis = nowMillis + (hoursToExhaustion * HOUR_MS).toLong()
                }
            }

            if (used >= 100.0) {
                probability = 100
                riskLevel = RiskLevel.DEPLETED
            } else if (remainingDays == null || remainingDays <= 0.0) {
                probability = when {
                    used >= 85.0 -> 75
                    used >= 60.0 -> 40
                    else -> 5
                }
                riskLevel = riskFromProb(probability)
            } else if (used <= 0.05 && burnRatePerDay <= 0.1) {
                probability = 2
                riskLevel = RiskLevel.LOW
                sigmaTotal = 3.0
            } else {
                val cycleStd = dailyBucketStd(cycleSamples, used, nowMillis)
                val observedStds = listOfNotNull(cycleStd, priorStd)
                val rawDayStd = if (observedStds.isNotEmpty()) observedStds.average() else 0.0
                val minDayStd = max(3.5, 0.32 * max(burnRatePerDay, baseDailyBudget * 0.5))
                val sigmaDay = max(rawDayStd, minDayStd)
                val kEff = if (priorMean != null) PRIOR_WEIGHT_DAYS else 0.75
                sigmaTotal = sigmaDay * sqrt(
                    max(0.02, remEffDays + (remEffDays * remEffDays) / (dEff + kEff))
                )
                val expectedBurn = burnRatePerDay * remEffDays
                val zScore = (expectedBurn - remaining) / max(1.0, sigmaTotal)
                probability = (normalCdf(zScore) * 100.0).roundToInt().coerceIn(1, 99)
                riskLevel = riskFromProb(probability)
            }
        } else {
            val maxGapHours = 12.0
            val cycleIntervals = intervalRates(cycleSamples, maxGapHours)
            val allIntervals = intervalRates(samples, maxGapHours)

            val windowAvgRate = if (elapsedHours != null && elapsedHours >= 0.05 && used > 0.0) {
                used / elapsedHours
            } else null

            val halfLifeHours = 1.5
            var observedMean: Double? = null
            var observedStd: Double? = null
            val activeIntervals = if (cycleIntervals.size >= 2) cycleIntervals else allIntervals
            if (activeIntervals.isNotEmpty()) {
                val weights = DoubleArray(activeIntervals.size)
                val values = DoubleArray(activeIntervals.size)
                var totalWeight = 0.0
                activeIntervals.forEachIndexed { idx, iv ->
                    val ageHours = max(0.0, (nowMillis - iv.endTimeMillis) / HOUR_MS)
                    val decay = 0.5.pow(ageHours / halfLifeHours)
                    val w = max(1e-4, iv.dtHours * decay)
                    weights[idx] = w
                    values[idx] = iv.ratePerHour
                    totalWeight += w
                }
                if (totalWeight > 0.0) {
                    var meanAcc = 0.0
                    for (i in weights.indices) meanAcc += weights[i] * values[i]
                    observedMean = meanAcc / totalWeight
                    if (values.size >= 2) {
                        var varAcc = 0.0
                        for (i in weights.indices) {
                            val diff = values[i] - observedMean
                            varAcc += weights[i] * diff * diff
                        }
                        observedStd = sqrt(max(0.0, varAcc / totalWeight))
                    }
                }
            }

            burnRate = when {
                observedMean != null && windowAvgRate != null -> {
                    val hw = min(0.75, cycleIntervals.size / 8.0)
                    hw * observedMean + (1.0 - hw) * windowAvgRate
                }
                observedMean != null -> observedMean
                windowAvgRate != null -> windowAvgRate
                else -> 0.0
            }

            safePace = if (hoursUntilReset != null && hoursUntilReset > 0.0) {
                remaining / hoursUntilReset
            } else null

            projectedUsedAtReset = if (hoursUntilReset != null && hoursUntilReset > 0.0) {
                used + burnRate * hoursUntilReset
            } else used

            if (used >= 100.0) {
                hoursToExhaustion = 0.0
                estimatedExhaustionAtMillis = nowMillis
                exhaustsBeforeReset = true
            } else if (burnRate > 0.01) {
                hoursToExhaustion = remaining / burnRate
                if (hoursUntilReset != null) {
                    exhaustsBeforeReset = hoursToExhaustion < hoursUntilReset
                    if (hoursToExhaustion <= hoursUntilReset * 2.0) {
                        estimatedExhaustionAtMillis = nowMillis + (hoursToExhaustion * HOUR_MS).toLong()
                    }
                } else {
                    estimatedExhaustionAtMillis = nowMillis + (hoursToExhaustion * HOUR_MS).toLong()
                }
            }

            if (used >= 100.0) {
                probability = 100
                riskLevel = RiskLevel.DEPLETED
            } else if (hoursUntilReset == null || hoursUntilReset <= 0.0) {
                probability = when {
                    used >= 85.0 -> 75
                    used >= 60.0 -> 40
                    else -> 5
                }
                riskLevel = riskFromProb(probability)
            } else if (used <= 0.01 && burnRate <= 0.01) {
                probability = 2
                riskLevel = RiskLevel.LOW
                sigmaTotal = 4.0
            } else {
                val expectedBurn = burnRate * hoursUntilReset
                sigmaTotal = if (observedStd != null && activeIntervals.size >= 2) {
                    val rateFloor = 0.35 * max(max(burnRate, safePace ?: 0.0), 1.0)
                    val sigmaRate = max(observedStd, rateFloor)
                    max(sigmaRate * sqrt(hoursUntilReset * min(hoursUntilReset, 1.0)), 4.0)
                } else {
                    max(0.35 * max(expectedBurn, remaining * 0.5), 6.0)
                }
                val zScore = (expectedBurn - remaining) / sigmaTotal
                probability = (normalCdf(zScore) * 100.0).roundToInt().coerceIn(1, 99)
                riskLevel = riskFromProb(probability)
            }
        }

        val projUsedClamped = projectedUsedAtReset.coerceIn(used, 100.0)
        val projUsedLow = (projectedUsedAtReset - sigmaTotal).coerceIn(used, 100.0)
        val projUsedHigh = (projectedUsedAtReset + sigmaTotal).coerceIn(used, 100.0)

        val projRemClamped = (100.0 - projUsedClamped).coerceIn(0.0, 100.0)
        val projRemLow = (100.0 - projUsedHigh).coerceIn(0.0, 100.0)
        val projRemHigh = (100.0 - projUsedLow).coerceIn(0.0, 100.0)

        val rawPoints = cycleSamples.map {
            HistoryPoint(it.recordedAtMillis, it.usedPercent.coerceIn(0.0, 100.0))
        }.toMutableList()
        if (rawPoints.isEmpty() || nowMillis - rawPoints.last().timeMillis >= 10_000L) {
            rawPoints.add(HistoryPoint(nowMillis, used))
        }
        val seriesPoints = downsample(rawPoints, MAX_SERIES_POINTS)

        val confidence = when {
            cycleSamples.size >= 10 -> "high"
            cycleSamples.size >= 3 -> "medium"
            else -> "learning"
        }

        return WindowForecast(
            kind = kind,
            isDailyWindow = isLongWindow,
            burnRatePerHour = burnRate,
            burnRatePerDay = burnRatePerDay,
            safePacePerHour = safePace,
            dailyBudgetPerDay = dailyBudgetPerDay,
            dailyBudgetMode = dailyBudgetMode,
            usedLast24h = usedLast24h,
            dailyWarningLevel = dailyWarningLevel,
            expectedUsedNow = expectedUsedNow,
            paceDelta = paceDelta,
            projectedUsedAtReset = min(projectedUsedAtReset, 999.0),
            projectedRemainingClamped = projRemClamped,
            projectedRemainingLow = projRemLow,
            projectedRemainingHigh = projRemHigh,
            depletionProbability = probability,
            riskLevel = riskLevel,
            exhaustsBeforeReset = exhaustsBeforeReset,
            hoursToExhaustion = hoursToExhaustion,
            estimatedExhaustionAtMillis = estimatedExhaustionAtMillis,
            sampleCount = cycleSamples.size,
            confidence = confidence,
            historyPoints = seriesPoints
        )
    }

    fun pickFocusForecast(session: WindowForecast?, weekly: WindowForecast?): WindowForecast? {
        if (session == null) return weekly
        if (weekly == null) return session
        val sScore = session.depletionProbability
        val wScore = weekly.depletionProbability + when (weekly.dailyWarningLevel) {
            DailyWarningLevel.EXCEEDED -> 35
            DailyWarningLevel.APPROACHING -> 15
            else -> 0
        }
        return if (wScore > sScore) weekly else session
    }

    fun formatEtaHeadline(
        forecast: WindowForecast,
        resetText: String,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        if (forecast.riskLevel == RiskLevel.DEPLETED) {
            return if (resetText.isNotBlank()) "Out of usage · $resetText" else "Out of usage"
        }
        val exhaustMs = forecast.estimatedExhaustionAtMillis
        if (forecast.exhaustsBeforeReset && exhaustMs != null) {
            val left = formatDuration(exhaustMs - nowMillis)
            val clock = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
                .withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochMilli(exhaustMs))
            return if (left.isNotBlank()) "Likely out in ~$left ($clock)" else "Likely out very soon"
        }
        if (exhaustMs != null && forecast.burnRatePerHour > 0.05) {
            val left = formatDuration(exhaustMs - nowMillis)
            if (left.isNotBlank()) return "At current pace: ~$left (safe)"
        }
        return "On track to last until reset"
    }

    fun formatDailyWarning(forecast: WindowForecast): String? {
        if (!forecast.isDailyWindow) return null
        val used24 = forecast.usedLast24h ?: return null
        val budget = forecast.dailyBudgetPerDay ?: return null
        val uStr = formatPercent(used24)
        val bStr = formatDailyRate(budget)
        val label = if (forecast.dailyBudgetMode == "dynamic") "allowance" else "budget"
        return when (forecast.dailyWarningLevel) {
            DailyWarningLevel.EXCEEDED -> "Last 24h: $uStr used · over $bStr $label"
            DailyWarningLevel.APPROACHING -> "Last 24h: $uStr used · near $bStr $label"
            else -> null
        }
    }

    fun formatDuration(deltaMillis: Long): String {
        val totalMinutes = (deltaMillis / 60_000L).coerceAtLeast(0L)
        if (totalMinutes <= 0L) return ""
        val days = totalMinutes / 1440L
        val hours = (totalMinutes % 1440L) / 60L
        val mins = totalMinutes % 60L
        return when {
            days > 0L -> if (hours > 0L) "${days}d ${hours}h" else "${days}d"
            hours > 0L -> if (mins > 0L) "${hours}h ${mins}m" else "${hours}h"
            else -> "${mins}m"
        }
    }

    fun formatHourlyRate(value: Double?): String {
        if (value == null || !value.isFinite()) return "—"
        return if (value >= 10.0) String.format(Locale.US, "%.0f%%/h", value)
        else String.format(Locale.US, "%.1f%%/h", value)
    }

    fun formatDailyRate(value: Double?): String {
        if (value == null || !value.isFinite()) return "—"
        return if (value >= 20.0) String.format(Locale.US, "%.0f%%/d", value)
        else String.format(Locale.US, "%.1f%%/d", value)
    }

    fun formatPercent(value: Double?): String {
        if (value == null || !value.isFinite()) return "—"
        return if (value >= 20.0) String.format(Locale.US, "%.0f%%", value)
        else String.format(Locale.US, "%.1f%%", value)
    }

    private fun riskFromProb(probability: Int): RiskLevel = when {
        probability >= 70 -> RiskLevel.HIGH
        probability >= 35 -> RiskLevel.MODERATE
        else -> RiskLevel.LOW
    }

    private fun normalCdf(z: Double): Double = 0.5 * (1.0 + erf(z / sqrt(2.0)))

    private fun erf(x: Double): Double {
        val sign = if (x < 0) -1.0 else 1.0
        val ax = abs(x)
        val t = 1.0 / (1.0 + 0.3275911 * ax)
        val y = 1.0 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-ax * ax)
        return sign * y
    }

    private fun splitCycles(samples: List<UsageSample>): List<List<UsageSample>> {
        if (samples.isEmpty()) return emptyList()
        val cycles = mutableListOf(mutableListOf(samples.first()))
        for (i in 1 until samples.size) {
            val prev = cycles.last().last()
            val curr = samples[i]
            val sameReset = if (prev.resetsAtMillis != null && curr.resetsAtMillis != null) {
                abs(curr.resetsAtMillis - prev.resetsAtMillis) <= 600_000L
            } else true
            val sharpDrop = (prev.usedPercent - curr.usedPercent) >= 10.0
            if (!sameReset || sharpDrop) cycles.add(mutableListOf(curr)) else cycles.last().add(curr)
        }
        return cycles
    }

    private fun currentCycleSamples(samples: List<UsageSample>, resetsAtMillis: Long?): List<UsageSample> {
        if (samples.isEmpty()) return emptyList()
        val cycle = mutableListOf<UsageSample>()
        var nextUsed: Double? = null
        for (sample in samples.asReversed()) {
            if (resetsAtMillis != null && sample.resetsAtMillis != null) {
                if (abs(sample.resetsAtMillis - resetsAtMillis) > 600_000L) break
            }
            if (nextUsed != null && sample.usedPercent - nextUsed >= 10.0) break
            cycle.add(sample)
            nextUsed = sample.usedPercent
        }
        cycle.reverse()
        return cycle
    }

    private fun priorCycleDailyRates(
        samples: List<UsageSample>,
        currentCycle: List<UsageSample>,
        totalDays: Double
    ): Pair<Double?, Double?> {
        val priorCount = max(0, samples.size - currentCycle.size)
        if (priorCount < 2) return null to null
        val cycles = splitCycles(samples.subList(0, priorCount))
        val rates = mutableListOf<Double>()
        val weights = mutableListOf<Double>()
        cycles.forEachIndexed { idx, cycle ->
            if (cycle.isEmpty()) return@forEachIndexed
            val first = cycle.first()
            val last = cycle.last()
            val peakUsed = cycle.maxOf { it.usedPercent }.coerceIn(0.0, 100.0)
            val spanDays = (last.recordedAtMillis - first.recordedAtMillis) / DAY_MS
            val elapsedDays = last.resetsAtMillis?.let { r ->
                val remDays = max(0.0, (r - last.recordedAtMillis) / DAY_MS)
                (totalDays - remDays).takeIf { it > 0.0 }
            }
            val effDays = max(elapsedDays ?: 0.0, spanDays)
            if (effDays < 0.5) return@forEachIndexed
            val dailyRate = peakUsed / max(1.0, effDays)
            val recencyWeight = 0.75.pow((cycles.size - 1 - idx).toDouble()) * min(effDays, totalDays)
            rates.add(dailyRate)
            weights.add(max(0.1, recencyWeight))
        }
        if (rates.isEmpty()) return null to null
        val wSum = weights.sum()
        val mean = rates.indices.sumOf { weights[it] * rates[it] } / wSum
        if (rates.size >= 2) {
            val variance = rates.indices.sumOf { weights[it] * (rates[it] - mean).pow(2) } / wSum
            return mean to sqrt(max(0.0, variance))
        }
        return mean to null
    }

    private fun rolling24hUsage(
        cycleSamples: List<UsageSample>,
        used: Double,
        nowMillis: Long,
        elapsedHours: Double?
    ): Pair<Double, Long> {
        val pts = cycleSamples
            .filter { it.recordedAtMillis <= nowMillis }
            .map { it.recordedAtMillis to it.usedPercent.coerceIn(0.0, 100.0) }
            .toMutableList()
        if (pts.isEmpty() || pts.last().first < nowMillis) pts.add(nowMillis to used)

        if (elapsedHours != null && elapsedHours <= 24.0) {
            val cycleStart = nowMillis - (max(0.0, elapsedHours) * HOUR_MS).toLong()
            if (pts.first().second > 0.05 && pts.first().first > cycleStart) {
                pts.add(0, cycleStart to 0.0)
            }
            var activeStart = nowMillis
            for (i in 0 until pts.size - 1) {
                if (pts[i + 1].second - pts[i].second >= 0.05) {
                    activeStart = pts[i].first
                    break
                }
            }
            return max(0.0, used) to activeStart
        }

        val cutoff = nowMillis - DAY_MS.toLong()
        var uCutoff = pts.first().second
        if (pts.first().first <= cutoff) {
            for (i in 0 until pts.size - 1) {
                val (t0, u0) = pts[i]
                val (t1, u1) = pts[i + 1]
                if (t0 <= cutoff && cutoff <= t1) {
                    val span = (t1 - t0).toDouble()
                    uCutoff = if (span > 0.0) u0 + (u1 - u0) * ((cutoff - t0) / span) else u1
                    break
                }
            }
        }

        val used24h = max(0.0, used - uCutoff)
        var activeStart = nowMillis
        if (used24h >= 0.05) {
            for (i in 0 until pts.size - 1) {
                val (t0, u0) = pts[i]
                val (t1, u1) = pts[i + 1]
                if (t1 <= cutoff) continue
                val segT = if (t0 < cutoff) cutoff else t0
                val segU = if (t0 < cutoff) uCutoff else u0
                if (u1 - segU >= 0.05) {
                    activeStart = segT
                    break
                }
            }
        }
        return used24h to activeStart
    }

    private fun dailyBucketStd(
        cycleSamples: List<UsageSample>,
        used: Double,
        nowMillis: Long
    ): Double? {
        val pts = cycleSamples
            .filter { it.recordedAtMillis <= nowMillis }
            .map { it.recordedAtMillis to it.usedPercent.coerceIn(0.0, 100.0) }
            .toMutableList()
        if (pts.isEmpty() || pts.last().first < nowMillis) pts.add(nowMillis to used)
        val totalSpanHours = (pts.last().first - pts.first().first) / HOUR_MS
        if (totalSpanHours < 36.0) return null

        fun interpAt(target: Long): Double {
            if (target <= pts.first().first) return pts.first().second
            if (target >= pts.last().first) return pts.last().second
            for (i in 0 until pts.size - 1) {
                val (t0, u0) = pts[i]
                val (t1, u1) = pts[i + 1]
                if (t0 <= target && target <= t1) {
                    val span = (t1 - t0).toDouble()
                    return if (span <= 0.0) u1 else u0 + (u1 - u0) * ((target - t0) / span)
                }
            }
            return pts.last().second
        }

        val nFullDays = (totalSpanHours / 24.0).toInt()
        if (nFullDays < 2) return null
        val deltas = (0 until nFullDays).map { i ->
            val endT = nowMillis - i * DAY_MS.toLong()
            val startT = endT - DAY_MS.toLong()
            max(0.0, interpAt(endT) - interpAt(startT))
        }
        val mean = deltas.average()
        val variance = deltas.sumOf { (it - mean).pow(2) } / deltas.size
        return sqrt(max(0.0, variance))
    }

    private data class IntervalRate(val endTimeMillis: Long, val dtHours: Double, val ratePerHour: Double)

    private fun intervalRates(samples: List<UsageSample>, maxGapHours: Double): List<IntervalRate> {
        val result = mutableListOf<IntervalRate>()
        for (i in 0 until samples.size - 1) {
            val prev = samples[i]
            val curr = samples[i + 1]
            val dtSec = (curr.recordedAtMillis - prev.recordedAtMillis) / 1000.0
            if (dtSec < 60.0) continue
            val dtHours = dtSec / 3600.0
            if (dtHours > maxGapHours) continue
            if (prev.resetsAtMillis != null && curr.resetsAtMillis != null &&
                abs(curr.resetsAtMillis - prev.resetsAtMillis) > 600_000L
            ) continue
            val delta = curr.usedPercent - prev.usedPercent
            if (delta < -2.0) continue
            result.add(IntervalRate(curr.recordedAtMillis, dtHours, max(0.0, delta) / dtHours))
        }
        return result
    }

    private fun downsample(points: List<HistoryPoint>, maxPoints: Int): List<HistoryPoint> {
        if (points.size <= maxPoints) return points
        val step = (points.size - 1) / (maxPoints - 1).toDouble()
        val result = MutableList(maxPoints - 1) { idx -> points[(idx * step).roundToInt()] }
        result.add(points.last())
        return result
    }
}
