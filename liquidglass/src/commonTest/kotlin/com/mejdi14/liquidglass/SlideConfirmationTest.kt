package com.mejdi14.liquidglass

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SlideConfirmationTest {
    private val state = GlassActionState()
    private val attempts = mutableListOf<GlassActionAttempt>()
    private fun binding(threshold: Float = 0.9f) = SlideConfirmation(state, threshold) { attempts += it }

    @Test
    fun acceptsPositiveFractionsThroughOne() {
        for (invalid in listOf(-1f, 0f, 1.01f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> { binding(invalid) }
        }
        val slide = binding(1f)
        slide.start()
        slide.move(0.999f)
        slide.release()
        assertTrue(attempts.isEmpty())
    }

    @Test
    fun releaseUsesFinalPositionIncludingExactThreshold() {
        for (position in listOf(0.8999f, 0.9f, 0.9001f)) {
            val slide = binding()
            assertTrue(slide.start())
            slide.move(0.99f)
            slide.move(position)
            assertEquals(GlassActionStatus.Idle, state.status)
            slide.release()
            assertEquals(if (position < 0.9f) 0 else 1, attempts.size)
            state.reset()
            attempts.clear()
        }
    }

    @Test
    fun endClaimsBeforeDispatchAndLocksThroughRejectionUntilReset() {
        val slide = binding()
        slide.start()
        slide.move(1f)
        assertEquals(GlassActionStatus.Pending, state.status)
        slide.release()
        assertFalse(slide.confirm())
        attempts.single().fail()
        assertEquals(GlassActionStatus.Failed, state.status)
        assertFalse(slide.confirm())
        assertFalse(binding().start())
        state.reset()
        assertTrue(binding().confirm())
        attempts.last().succeed()
        assertFalse(binding().confirm())
        assertEquals(GlassActionStatus.Succeeded, state.status)
        assertEquals(2, attempts.size)
    }

    @Test
    fun resetInCallbackCannotRearmTheSameGesture() {
        val slide = SlideConfirmation(state, 0.8f) {
            assertEquals(GlassActionStatus.Pending, state.status)
            attempts += it
            state.reset()
        }
        slide.start()
        slide.move(1.2f)
        slide.move(1f)
        slide.release()
        assertEquals(1, attempts.size)
        assertFalse(slide.confirm())
        assertTrue(binding().start())
    }

    @Test
    fun staleOrCanceledInputNeverConfirms() {
        val slide = binding()
        slide.move(1f)
        slide.start()
        slide.move(0.96f)
        slide.cancel()
        slide.release()
        slide.start()
        slide.move(Float.NaN)
        slide.move(1f)
        slide.start()
        slide.move(0.96f)
        state.reset()
        slide.release()
        assertTrue(attempts.isEmpty())
    }
}
