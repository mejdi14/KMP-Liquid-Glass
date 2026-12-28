package com.mejdi14.liquidglass

import androidx.compose.runtime.Immutable

/** A Gregorian calendar date. Years are 1–9999, months 1–12. Invalid dates are rejected. */
@Immutable
public data class GlassDate(public val year: Int, public val month: Int, public val day: Int) {
    init {
        require(year in 1..9999 && month in 1..12 && day in 1..daysInMonth(year, month)) {
            "Invalid Gregorian date $year-$month-$day"
        }
    }
}

internal fun daysInMonth(year: Int, month: Int): Int = when (month) {
    2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
    4, 6, 9, 11 -> 30
    else -> 31
}

/** Wall clock time at minute precision. Hours are 0–23 even on a twelve-hour reel. */
@Immutable
public data class GlassTime(public val hour: Int, public val minute: Int) {
    init {
        require(hour in 0..23 && minute in 0..59) { "Invalid local time $hour:$minute" }
    }
}

/**
 * The non-null parts select the wheels to show. Supply a date, a time, or both.
 * No system clock, time zone or offset is consulted. Callers mapping to an instant own
 * the policy for local times that occur twice or are skipped.
 */
@Immutable
public data class GlassReelValue(public val date: GlassDate? = null, public val time: GlassTime? = null) {
    init {
        require(date != null || time != null) { "At least one local date or time is required" }
    }
}

/** Display a separate AM/PM field with hours 1–12, or use hours 0–23. */
public enum class GlassHourCycle { H12, H24 }

/** Reading order before mirroring for the layout direction. Time follows the date. */
public enum class GlassDateOrder { MonthDayYear, DayMonthYear, YearMonthDay }

/** A wheel and its default English accessibility [label]. */
public enum class GlassReelField(public val label: String) {
    Year("Year"), Month("Month"), Day("Day"), Hour("Hour"), Minute("Minute"), Period("Period");

    /**
     * Default English wheel text. Months start at 1. Hour receives 1–12 or 0–23 according to
     * the cycle. Period receives 0 for morning and 1 for afternoon. Minutes use two digits.
     */
    public fun format(number: Int): String = when (this) {
        Month -> months[number - 1]
        Period -> if (number == 0) "AM" else "PM"
        Minute -> number.toString().padStart(2, '0')
        else -> number.toString()
    }
}

private val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
