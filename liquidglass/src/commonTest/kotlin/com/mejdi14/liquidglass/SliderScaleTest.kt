package com.mejdi14.liquidglass

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SliderScaleTest {
    @Test
    fun fractionalStopsStartAtMinimumAndTiesGoUp() {
        val scale = SliderScale(-0.75f..1.25f, 7)
        assertEquals(-0.75f, scale.normalize(-10f))
        assertEquals(-0.5f, scale.normalize(-0.625f))
        assertEquals(1.25f, scale.normalize(2f))
        assertEquals(0.25f, scale.move(0f, 1, page = false))
        val odd = SliderScale(1f..9f, 3)
        assertEquals(3f, odd.at(0.3))
        assertEquals(7f, odd.move(9f, -1, page = true))
    }

    @Test
    fun preserveExactEndpointsAcrossLargeAndAsymmetricSpans() {
        for (steps in listOf(0, 3, Int.MAX_VALUE)) {
            val scale = SliderScale(-Float.MAX_VALUE..Float.MAX_VALUE, steps)
            assertEquals(0f, scale.at(0.5))
            assertEquals(0.5f, scale.fraction(0f))
            assertEquals(-Float.MAX_VALUE, scale.at(0.0))
            assertEquals(Float.MAX_VALUE, scale.at(1.0))
            assertEquals(0.1f, SliderScale(-Float.MAX_VALUE..0.1f, steps).at(1.0))
        }
        val continuous = SliderScale(0f..100f, 0)
        assertEquals(12.345f, continuous.normalize(12.345f))
        assertEquals(89f, continuous.move(99f, -1, page = true))
        assertEquals(100f, continuous.move(99f, 1, page = false))
    }

    @Test
    fun rejectInvalidInputs() {
        for (bad in listOf(Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> { SliderScale(0f..1f, 0).normalize(bad) }
            assertFailsWith<IllegalArgumentException> { SliderScale(bad..1f, 0) }
            assertFailsWith<IllegalArgumentException> { SliderScale(0f..bad, 0) }
        }
        assertFailsWith<IllegalArgumentException> { SliderScale(1f..1f, 0) }
        assertFailsWith<IllegalArgumentException> { SliderScale(1f..0f, 0) }
        assertFailsWith<IllegalArgumentException> { SliderScale(0f..1f, -1) }
    }

    @Test
    fun axisMirrorsPhysicalEndsAndDeclinesInputWithoutTravel() {
        for (rtl in listOf(false, true)) {
            val axis = TrackAxis(120f, 10f, rtl)
            assertEquals(if (rtl) 85f else 35f, axis.center(0.25f))
            assertEquals(0.25, axis.fraction(axis.center(0.25f)))
            assertEquals(if (rtl) 1.0 else 0.0, axis.fraction(-100f))
            assertEquals(if (rtl) 0.0 else 1.0, axis.fraction(121f))
            for (width in listOf(0f, 16f, 20f)) {
                val fixed = TrackAxis(width, 10f, rtl)
                assertEquals(width / 2, fixed.center(1f))
                assertNull(fixed.fraction(0f))
            }
        }
    }

    @Test
    fun finishOnceAfterAChangeEvenIfReturningToStart() {
        val edit = SliderEdit(1f)
        assertFalse(edit.propose(1f))
        assertTrue(edit.propose(3f))
        assertFalse(edit.propose(3f))
        assertTrue(edit.propose(1f))
        assertTrue(edit.finish())
        assertFalse(edit.finish())
        assertFalse(edit.propose(3f))
        assertFalse(SliderEdit(1f).finish())
        val cancelled = SliderEdit(1f)
        assertTrue(cancelled.propose(2f))
        cancelled.cancel()
        assertFalse(cancelled.finish())
    }
}
