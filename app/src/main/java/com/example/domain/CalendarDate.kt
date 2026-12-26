package com.example.domain

import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

/**
 * Pure Kotlin civil date backed by epoch days (days since 1970-01-01).
 * Works uniformly on minSdk 24+ without requiring API 26+ java.time desugaring.
 */
@JvmInline
value class CalendarDate(val epochDay: Long) : Comparable<CalendarDate> {

    override fun compareTo(other: CalendarDate): Int = epochDay.compareTo(other.epochDay)

    operator fun plus(days: Int): CalendarDate = plusDays(days.toLong())
    operator fun minus(days: Int): CalendarDate = plusDays(-days.toLong())

    fun plusDays(days: Long): CalendarDate = CalendarDate(epochDay + days)
    fun minusDays(days: Long): CalendarDate = CalendarDate(epochDay - days)

    val parts: DateParts
        get() = civilFromDays(epochDay)

    val year: Int get() = parts.year
    val month: Int get() = parts.month // 1..12
    val dayOfMonth: Int get() = parts.day // 1..31

    /** 1 = Monday .. 7 = Sunday (ISO-8601) */
    val dayOfWeekIso: Int
        get() {
            // 1970-01-01 was a Thursday (4)
            val mod = (((epochDay + 3L) % 7L) + 7L) % 7L
            return mod.toInt() + 1
        }

    fun startOfWeekMonday(): CalendarDate = minusDays((dayOfWeekIso - 1).toLong())

    fun weekDays(): List<CalendarDate> {
        val start = startOfWeekMonday()
        return (0 until 7).map { start.plusDays(it.toLong()) }
    }

    fun firstOfMonth(): CalendarDate = of(year, month, 1)

    fun lengthOfMonth(): Int = daysInMonth(year, month)

    fun plusMonths(months: Int): CalendarDate {
        val totalMonths = (year * 12) + (month - 1) + months
        val newYear = Math.floorDiv(totalMonths, 12)
        val newMonth = Math.floorMod(totalMonths, 12) + 1
        val maxDay = daysInMonth(newYear, newMonth)
        return of(newYear, newMonth, dayOfMonth.coerceAtMost(maxDay))
    }

    /**
     * Returns 35 or 42 dates (5 or 6 full Monday..Sunday rows) covering the month grid.
     */
    fun monthGridDates(): List<CalendarDate> {
        val first = firstOfMonth()
        val leadingEmpty = first.dayOfWeekIso - 1
        val daysCount = lengthOfMonth()
        val totalCells = if (leadingEmpty + daysCount <= 35) 35 else 42
        val gridStart = first.minusDays(leadingEmpty.toLong())
        return (0 until totalCells).map { gridStart.plusDays(it.toLong()) }
    }

    fun shortWeekdayLabel(): String = when (dayOfWeekIso) {
        1 -> "Mon"
        2 -> "Tue"
        3 -> "Wed"
        4 -> "Thu"
        5 -> "Fri"
        6 -> "Sat"
        else -> "Sun"
    }

    fun narrowWeekdayLabel(): String = when (dayOfWeekIso) {
        1 -> "M"
        2 -> "T"
        3 -> "W"
        4 -> "T"
        5 -> "F"
        6 -> "S"
        else -> "S"
    }

    fun fullWeekdayLabel(): String = when (dayOfWeekIso) {
        1 -> "Monday"
        2 -> "Tuesday"
        3 -> "Wednesday"
        4 -> "Thursday"
        5 -> "Friday"
        6 -> "Saturday"
        else -> "Sunday"
    }

    fun shortMonthLabel(): String = MONTH_SHORT.getOrElse(month - 1) { "" }

    fun fullMonthLabel(): String = MONTH_FULL.getOrElse(month - 1) { "" }

    fun formatDayHeader(): String {
        val p = parts
        return "${shortMonthLabel()} ${p.day}, ${p.year}"
    }

    fun formatMonthYear(): String {
        val p = parts
        return "${fullMonthLabel()} ${p.year}"
    }

    fun formatShortDate(): String {
        val p = parts
        return "${shortMonthLabel()} ${p.day}"
    }

    fun formatRelativeOrShort(today: CalendarDate = today()): String = when (epochDay - today.epochDay) {
        0L -> "Today"
        1L -> "Tomorrow"
        -1L -> "Yesterday"
        else -> "${shortWeekdayLabel()}, ${formatShortDate()}"
    }

    data class DateParts(val year: Int, val month: Int, val day: Int)

    companion object {
        private val MONTH_SHORT = listOf(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
        )
        private val MONTH_FULL = listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )

        fun today(): CalendarDate {
            val cal = Calendar.getInstance()
            return of(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH)
            )
        }

        fun fromEpochMillis(millis: Long): CalendarDate {
            val cal = Calendar.getInstance().apply { timeInMillis = millis }
            return of(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH)
            )
        }

        fun of(year: Int, month: Int, day: Int): CalendarDate {
            return CalendarDate(daysFromCivil(year, month, day))
        }

        fun isLeapYear(year: Int): Boolean {
            return (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)
        }

        fun daysInMonth(year: Int, month: Int): Int = when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if (isLeapYear(year)) 29 else 28
            else -> 30
        }

        /** Howard Hinnant's civil-from-days / days-from-civil algorithms */
        private fun daysFromCivil(yIn: Int, m: Int, d: Int): Long {
            val y = yIn.toLong() - (if (m <= 2) 1L else 0L)
            val era = (if (y >= 0) y else y - 399L) / 400L
            val yoe = y - era * 400L
            val doy = (153L * (m + (if (m > 2) -3 else 9)) + 2L) / 5L + d - 1L
            val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
            return era * 146097L + doe - 719468L
        }

        private fun civilFromDays(zIn: Long): DateParts {
            val z = zIn + 719468L
            val era = (if (z >= 0) z else z - 146096L) / 146097L
            val doe = z - era * 146097L
            val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
            val y = yoe + era * 400L
            val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
            val mp = (5L * doy + 2L) / 153L
            val d = doy - (153L * mp + 2L) / 5L + 1L
            val m = mp + (if (mp < 10L) 3L else -9L)
            val year = y + (if (m <= 2L) 1L else 0L)
            return DateParts(year.toInt(), m.toInt(), d.toInt())
        }
    }
}

object Formatters {
    fun formatDurationSeconds(totalSeconds: Int): String {
        val clamped = totalSeconds.coerceAtLeast(0)
        val hours = clamped / 3600
        val minutes = (clamped % 3600) / 60
        val seconds = clamped % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatDurationVerbose(totalSeconds: Int): String {
        val clamped = totalSeconds.coerceAtLeast(0)
        val hours = clamped / 3600
        val minutes = (clamped % 3600) / 60
        val seconds = clamped % 60
        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 && seconds > 0 -> "${minutes}m ${seconds}s"
            minutes > 0 -> "${minutes}m"
            else -> "${seconds}s"
        }
    }

    fun formatWeight(weight: Double, unit: String = "kg"): String {
        val rounded = if (abs(weight - weight.toLong()) < 0.01) {
            weight.toLong().toString()
        } else {
            String.format(Locale.US, "%.1f", weight).trimEnd('0').trimEnd('.')
        }
        return "$rounded $unit"
    }

    fun formatWeightNumber(weight: Double): String {
        return if (abs(weight - weight.toLong()) < 0.01) {
            weight.toLong().toString()
        } else {
            String.format(Locale.US, "%.1f", weight).trimEnd('0').trimEnd('.')
        }
    }

    fun formatRestShort(seconds: Int): String {
        if (seconds <= 0) return "No rest"
        val m = seconds / 60
        val s = seconds % 60
        return when {
            m > 0 && s > 0 -> "${m}m ${s}s"
            m > 0 -> "${m}m"
            else -> "${s}s"
        }
    }

    /**
     * Formats multi-word titles into Title Case while preserving exact whitespace,
     * hyphens, slashes, digits, and apostrophes inside words.
     */
    fun formatTitleCase(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        var atWordStart = true
        for (ch in input) {
            when {
                ch.isWhitespace() || ch == '-' || ch == '/' || ch == '(' || ch == '[' -> {
                    sb.append(ch)
                    atWordStart = true
                }
                ch.isLetter() -> {
                    sb.append(
                        if (atWordStart) ch.titlecaseChar() else ch.lowercaseChar()
                    )
                    atWordStart = false
                }
                ch.isDigit() -> {
                    sb.append(ch)
                    atWordStart = false
                }
                else -> {
                    sb.append(ch)
                    if (ch != '\'' && ch != '’') {
                        atWordStart = true
                    }
                }
            }
        }
        return sb.toString()
    }

    fun isTitleCaseFormatted(input: String): Boolean =
        input.any { it.isLetter() } && input == formatTitleCase(input)
}
