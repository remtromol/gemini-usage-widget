package com.local.geminiusage.data

import java.time.DayOfWeek
import java.time.Month
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

object ResetTimeParser {

    private val durationRegex = Regex(
        """(?:(\d+)\s*d(?:ays?)?)?\s*(?:(\d+)\s*h(?:rs?|ours?)?)?\s*(?:(\d+)\s*m(?:ins?|inutes?)?)?""",
        RegexOption.IGNORE_CASE
    )
    private val clockRegex = Regex(
        """\b(\d{1,2})(?::(\d{2}))?\s*(am|pm)?\b""",
        RegexOption.IGNORE_CASE
    )
    private val weekdayRegex = Regex(
        """\b(mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:rs(?:day)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val monthDayRegex = Regex(
        """\b(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\s+(\d{1,2})\b""",
        RegexOption.IGNORE_CASE
    )

    fun parseToEpochMillis(
        resetText: String,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val text = resetText.trim()
        if (text.isBlank()) return null

        val now = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMillis), zoneId)
        val lower = text.lowercase(Locale.US)

        if (lower.contains("in ")) {
            val afterIn = lower.substringAfter("in ")
            val m = durationRegex.find(afterIn)
            if (m != null) {
                val days = m.groupValues[1].toLongOrNull() ?: 0L
                val hours = m.groupValues[2].toLongOrNull() ?: 0L
                val mins = m.groupValues[3].toLongOrNull() ?: 0L
                if (days > 0 || hours > 0 || mins > 0) {
                    return now.plusDays(days).plusHours(hours).plusMinutes(mins).toInstant().toEpochMilli()
                }
            }
        }

        val timePair = parseClockTime(text)

        val mdMatch = monthDayRegex.find(text)
        if (mdMatch != null) {
            val month = parseMonth(mdMatch.groupValues[1])
            val day = mdMatch.groupValues[2].toIntOrNull()
            if (month != null && day != null && day in 1..31) {
                val hour = timePair?.first ?: 0
                val minute = timePair?.second ?: 0
                var candidate = runCatching {
                    now.withMonth(month.value).withDayOfMonth(day)
                        .withHour(hour).withMinute(minute).withSecond(0).withNano(0)
                }.getOrNull()
                if (candidate != null) {
                    if (!candidate.isAfter(now)) {
                        candidate = candidate.plusYears(1)
                    }
                    return candidate.toInstant().toEpochMilli()
                }
            }
        }

        val wdMatch = weekdayRegex.find(text)
        if (wdMatch != null) {
            val targetDow = parseDayOfWeek(wdMatch.groupValues[1])
            if (targetDow != null) {
                val hour = timePair?.first ?: now.hour
                val minute = timePair?.second ?: now.minute
                var candidate = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
                var daysAdded = 0
                while ((candidate.dayOfWeek != targetDow || !candidate.isAfter(now)) && daysAdded < 8) {
                    candidate = candidate.plusDays(1)
                    daysAdded++
                }
                return candidate.toInstant().toEpochMilli()
            }
        }

        if (lower.contains("tomorrow")) {
            val hour = timePair?.first ?: 0
            val minute = timePair?.second ?: 0
            return now.plusDays(1).withHour(hour).withMinute(minute).withSecond(0).withNano(0)
                .toInstant().toEpochMilli()
        }

        if (timePair != null) {
            var candidate = now.withHour(timePair.first).withMinute(timePair.second).withSecond(0).withNano(0)
            if (!candidate.isAfter(now)) {
                candidate = candidate.plusDays(1)
            }
            return candidate.toInstant().toEpochMilli()
        }

        return null
    }

    private fun parseClockTime(text: String): Pair<Int, Int>? {
        val matches = clockRegex.findAll(text).toList()
        val preferred = matches.firstOrNull {
            it.groupValues[2].isNotEmpty() || it.groupValues[3].isNotEmpty()
        } ?: return null

        var hour = preferred.groupValues[1].toIntOrNull() ?: return null
        val minute = preferred.groupValues[2].toIntOrNull() ?: 0
        val ampm = preferred.groupValues[3].lowercase(Locale.US)

        if (minute !in 0..59) return null
        if (ampm == "pm" && hour in 1..11) hour += 12
        if (ampm == "am" && hour == 12) hour = 0
        if (hour !in 0..23) return null
        return hour to minute
    }

    private fun parseDayOfWeek(token: String): DayOfWeek? = when (token.lowercase(Locale.US).take(3)) {
        "mon" -> DayOfWeek.MONDAY
        "tue" -> DayOfWeek.TUESDAY
        "wed" -> DayOfWeek.WEDNESDAY
        "thu" -> DayOfWeek.THURSDAY
        "fri" -> DayOfWeek.FRIDAY
        "sat" -> DayOfWeek.SATURDAY
        "sun" -> DayOfWeek.SUNDAY
        else -> null
    }

    private fun parseMonth(token: String): Month? = when (token.lowercase(Locale.US).take(3)) {
        "jan" -> Month.JANUARY
        "feb" -> Month.FEBRUARY
        "mar" -> Month.MARCH
        "apr" -> Month.APRIL
        "may" -> Month.MAY
        "jun" -> Month.JUNE
        "jul" -> Month.JULY
        "aug" -> Month.AUGUST
        "sep" -> Month.SEPTEMBER
        "oct" -> Month.OCTOBER
        "nov" -> Month.NOVEMBER
        "dec" -> Month.DECEMBER
        else -> null
    }
}
