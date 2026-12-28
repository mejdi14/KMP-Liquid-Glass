package com.mejdi14.liquidglass

import com.mejdi14.liquidglass.GlassReelField.*
import kotlin.test.*

class ReelModelTest {
    private fun date(year: Int, month: Int, day: Int) = GlassReelValue(GlassDate(year, month, day))
    private fun time(hour: Int, minute: Int) = GlassReelValue(time = GlassTime(hour, minute))
    private fun ReelModel.wheel(field: GlassReelField) = wheels.single { it.field == field }

    @Test
    fun replacingMonthOrYearPreservesTheDayWhenPossible() {
        for ((year, length) in listOf(1900 to 28, 2000 to 29, 2024 to 29, 2100 to 28)) {
            val january = ReelModel(date(year, 1, 31))
            val february = january.select(january.wheel(Month), 2)
            assertEquals(date(year, 2, length), february)
            val leap = ReelModel(february)
            assertEquals(1..length, leap.wheel(Day).rows)
            assertEquals(date(year + 1, 2, 28), leap.select(leap.wheel(Year), year + 1))
            assertEquals(date(year, 4, 30), january.select(january.wheel(Month), 4))
        }
    }

    @Test
    fun dateOrderAndYearLimitsRestrictDependentWheels() {
        val min = date(2024, 11, 12)
        val max = date(2026, 2, 23)
        val start = ReelModel(date(2023, 5, 1), min, max, order = GlassDateOrder.DayMonthYear)
        assertEquals(min, start.value)
        assertEquals(listOf(Day, Month, Year), start.wheels.map { it.field })
        assertEquals(12..30, start.wheel(Day).rows)
        assertEquals(11..12, start.wheel(Month).rows)
        val years = start.wheel(Year)
        assertEquals(2024, years.at(Int.MIN_VALUE))
        assertEquals(max, start.select(years, years.at(Int.MAX_VALUE)))
        val end = ReelModel(max, min, max, order = GlassDateOrder.YearMonthDay)
        assertEquals(listOf(Year, Month, Day), end.wheels.map { it.field })
        assertEquals(1..23, end.wheel(Day).rows)
        assertFalse(end.wheel(Month).wraps)
    }

    @Test
    fun noonAndMidnightAreDifferentPeriodsOfTwelve() {
        for (hour in 0..23) {
            val model = ReelModel(time(hour, 5), cycle = GlassHourCycle.H12)
            val clock = model.wheel(Hour)
            assertEquals(listOf(Hour, Minute, Period), model.wheels.map { it.field })
            assertEquals(hour / 12, model.wheel(Period).selected)
            assertEquals((hour + 11) % 12 + 1, clock.display(clock.selected))
            assertEquals(time(hour / 12 * 12, 5), model.typed(clock, 12))
            assertEquals(time((hour + 12) % 24, 5), model.select(model.wheel(Period), 1 - hour / 12))
            assertEquals(model.value, model.typed(clock, 0))
        }
        assertEquals(listOf(Hour, Minute), ReelModel(time(12, 0)).wheels.map { it.field })
        assertEquals("05", Minute.format(5))
        assertEquals("Feb", Month.format(2))
    }

    @Test
    fun minuteGridRoundsTiesForwardAndCarriesOnlyWithinTheInterval() {
        val clock = ReelModel(time(10, 5), minuteStep = 10)
        val minutes = clock.wheel(Minute)
        assertEquals(time(10, 10), clock.value)
        assertEquals(time(10, 30), clock.typed(minutes, 34))
        assertEquals(time(11, 0), clock.typed(minutes, 55))
        assertEquals(clock.value, clock.typed(minutes, 60))
        assertEquals(time(23, 45), ReelModel(time(23, 59), minuteStep = 15).value)
        val late = date(2024, 2, 28).copy(time = GlassTime(23, 59))
        val next = date(2024, 2, 29).copy(time = GlassTime(0, 0))
        assertEquals(next, ReelModel(late, min = late, minuteStep = 15).value)
        val finalDay = date(9999, 12, 31).copy(time = GlassTime(23, 59))
        assertEquals(GlassTime(23, 45), ReelModel(finalDay, minuteStep = 15).value.time)
    }

    @Test
    fun everyReachableRowRespectsBothLocalBoundsAcrossNewYear() {
        val min = date(2027, 12, 31).copy(time = GlassTime(23, 46))
        val max = date(2028, 1, 2).copy(time = GlassTime(1, 19))
        for (cycle in GlassHourCycle.entries) {
            fun model(value: GlassReelValue) = ReelModel(value, min, max, 15, cycle)
            val first = model(min)
            assertEquals(date(2028, 1, 1).copy(time = GlassTime(0, 0)), first.value)
            val last = model(max)
            assertEquals(0..15 step 15, last.wheel(Minute).rows)
            assertEquals(0..1, last.wheel(Hour).rows)
            for (day in 1..2) for (hour in 0..23) {
                val current = model(date(2028, 1, day).copy(time = GlassTime(hour, 45)))
                for (wheel in current.wheels) for (row in wheel.rows) {
                    val result = current.select(wheel, row)
                    val settled = model(result)
                    assertEquals(result, settled.value)
                    assertEquals(row, settled.wheel(wheel.field).selected)
                }
            }
        }
    }

    @Test
    fun invalidDatesModesAndEmptyGridsFailBeforeInput() {
        assertFailsWith<IllegalArgumentException> { date(2023, 2, 29) }
        assertFailsWith<IllegalArgumentException> { date(0, 1, 1) }
        assertFailsWith<IllegalArgumentException> { time(24, 0) }
        assertFailsWith<IllegalArgumentException> { GlassReelValue() }
        val value = time(9, 0)
        assertFailsWith<IllegalArgumentException> { ReelModel(value, min = date(2027, 1, 1)) }
        assertFailsWith<IllegalArgumentException> { ReelModel(value, minuteStep = 7) }
        assertFailsWith<IllegalArgumentException> { ReelModel(value, minuteStep = 0) }
        assertFailsWith<IllegalArgumentException> { ReelModel(value, time(10, 0), value) }
        assertFailsWith<IllegalArgumentException> { ReelModel(value, time(9, 1), time(9, 14), 15) }
        assertFailsWith<IllegalArgumentException> { ReelModel(value, min = time(23, 59), minuteStep = 5) }
    }
}
