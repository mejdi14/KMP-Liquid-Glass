package com.mejdi14.liquidglass

import com.mejdi14.liquidglass.GlassReelField.*
import kotlin.math.roundToInt

/** A contiguous run of selectable rows. H12 hours are chronological offsets from midnight/noon. */
internal class ReelWheel(
    val field: GlassReelField,
    val rows: IntProgression,
    val selected: Int,
    val wraps: Boolean,
    val twelveHour: Boolean = false,
) {
    val lastIndex = (rows.last - rows.first) / rows.step
    val index = (selected - rows.first) / rows.step

    fun at(i: Int): Int {
        val row = if (wraps) i.mod(lastIndex + 1) else i.coerceIn(0, lastIndex)
        return rows.first + row * rows.step
    }

    fun display(number: Int): Int = if (twelveHour && number == 0) 12 else number

    fun nearest(number: Float): Int {
        val delta = number.coerceIn(rows.first.toFloat(), rows.last.toFloat()) - rows.first
        return at((delta / rows.step).roundToInt())
    }
}

/** Intersect the interval with the minute grid first, then restrict each field by its prefix. */
internal class ReelModel(
    input: GlassReelValue,
    min: GlassReelValue? = null,
    max: GlassReelValue? = null,
    private val minuteStep: Int = 1,
    private val cycle: GlassHourCycle = GlassHourCycle.H24,
    order: GlassDateOrder = GlassDateOrder.MonthDayYear,
) {
    private val first: GlassReelValue
    private val last: GlassReelValue
    val value: GlassReelValue
    val wheels: List<ReelWheel>

    init {
        require(minuteStep > 0 && 60 % minuteStep == 0) { "minuteStep must divide 60" }
        for (limit in listOfNotNull(min, max)) {
            require((limit.date == null) == (input.date == null) && (limit.time == null) == (input.time == null)) {
                "Bounds must have the same fields as the reel"
            }
        }
        val low = min ?: GlassReelValue(input.date?.let { GlassDate(1, 1, 1) }, input.time?.let { GlassTime(0, 0) })
        val high = max ?: GlassReelValue(input.date?.let { GlassDate(9999, 12, 31) }, input.time?.let { GlassTime(23, 59) })
        first = requireNotNull(round(low, minuteStep - 1)) { "No selectable minute within bounds" }
        last = round(high, 0)!!
        require(first <= last) { "No selectable value within bounds" }
        value = normalize(input)
        wheels = buildList {
            value.date?.let { addDate(it, order) }
            value.time?.let { addTime(it) }
        }
    }

    private fun normalize(raw: GlassReelValue): GlassReelValue {
        val rounded = round(raw, minuteStep / 2) ?: return last
        return when {
            rounded < first -> first
            rounded > last -> last
            else -> rounded
        }
    }

    // Bias 0 floors, step - 1 ceils. A carry follows the local calendar, never an instant.
    private fun round(raw: GlassReelValue, bias: Int): GlassReelValue? {
        val time = raw.time ?: return raw
        val minute = time.hour * 60 + (time.minute + bias) / minuteStep * minuteStep
        if (minute < 1440) return raw.copy(time = GlassTime(minute / 60, minute % 60))
        val date = raw.date ?: return null
        val tomorrow = when {
            date.day < daysInMonth(date.year, date.month) -> date.copy(day = date.day + 1)
            date.month < 12 -> GlassDate(date.year, date.month + 1, 1)
            date.year < 9999 -> GlassDate(date.year + 1, 1, 1)
            else -> return null
        }
        return GlassReelValue(tomorrow, GlassTime(0, 0))
    }

    private fun MutableList<ReelWheel>.addDate(date: GlassDate, order: GlassDateOrder) {
        val low = first.date!!
        val high = last.date!!
        val year = ReelWheel(Year, low.year..high.year, date.year, false)
        val start = low.takeIf { it.year == date.year }
        val end = high.takeIf { it.year == date.year }
        val months = (start?.month ?: 1)..(end?.month ?: 12)
        val month = ReelWheel(Month, months, date.month, months == 1..12)
        val length = daysInMonth(date.year, date.month)
        val days = (start?.takeIf { it.month == date.month }?.day ?: 1)..
            (end?.takeIf { it.month == date.month }?.day ?: length)
        val day = ReelWheel(Day, days, date.day, days == 1..length)
        addAll(when (order) {
            GlassDateOrder.MonthDayYear -> listOf(month, day, year)
            GlassDateOrder.DayMonthYear -> listOf(day, month, year)
            GlassDateOrder.YearMonthDay -> listOf(year, month, day)
        })
    }

    private fun MutableList<ReelWheel>.addTime(time: GlassTime) {
        val low = first.time?.takeIf { first.date == value.date }
        val high = last.time?.takeIf { last.date == value.date }
        val start = low?.hour ?: 0
        val end = high?.hour ?: 23
        val twelve = cycle == GlassHourCycle.H12
        val period = time.hour / 12
        val base = if (twelve) period * 12 else 0
        val count = if (twelve) 12 else 24
        val hours = (start - base).coerceAtLeast(0)..(end - base).coerceAtMost(count - 1)
        add(ReelWheel(Hour, hours, time.hour - base, hours == 0 until count, twelve))
        val from = low?.takeIf { it.hour == time.hour }?.minute ?: 0
        val to = high?.takeIf { it.hour == time.hour }?.minute ?: (60 - minuteStep)
        val fullMinutes = from == 0 && to == 60 - minuteStep && from < to
        add(ReelWheel(Minute, from..to step minuteStep, time.minute, fullMinutes))
        if (twelve) add(ReelWheel(Period, start / 12..end / 12, period, false))
    }

    /** Reject malformed digits. Valid minute digits round on the entire local timeline. */
    fun typed(wheel: ReelWheel, number: Int): GlassReelValue {
        if (wheel.field == Minute && number in 0..59) {
            return normalize(value.copy(time = value.time!!.copy(minute = number)))
        }
        val target = when {
            !wheel.twelveHour -> number
            number in 1..12 -> number % 12
            else -> return value
        }
        return select(wheel, target)
    }

    fun select(wheel: ReelWheel, number: Int): GlassReelValue {
        if (number !in wheel.rows) return value
        val date = value.date
        val time = value.time
        val raw = when (wheel.field) {
            Month, Year -> {
                val year = if (wheel.field == Year) number else date!!.year
                val month = if (wheel.field == Month) number else date!!.month
                value.copy(date = GlassDate(year, month, minOf(date!!.day, daysInMonth(year, month))))
            }
            Day -> value.copy(date = date!!.copy(day = number))
            Hour -> value.copy(time = time!!.copy(hour = time.hour - wheel.selected + number))
            Minute -> value.copy(time = time!!.copy(minute = number))
            Period -> value.copy(time = time!!.copy(hour = time.hour % 12 + number * 12))
        }
        return normalize(raw)
    }
}

private operator fun GlassReelValue.compareTo(other: GlassReelValue): Int {
    val day = date?.let { it.year * 10000 + it.month * 100 + it.day } ?: 0
    val otherDay = other.date?.let { it.year * 10000 + it.month * 100 + it.day } ?: 0
    if (day != otherDay) return day.compareTo(otherDay)
    return (time?.let { it.hour * 60 + it.minute } ?: 0) - (other.time?.let { it.hour * 60 + it.minute } ?: 0)
}
