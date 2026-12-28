package com.mejdi14.liquidglass

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GlassSweepStateTest {
    private var animate = true
    private val state = GlassSweepState().apply { attach { animate } }
    private var changes = 0

    private fun begin() = assertNotNull(state.begin { changes++ })

    @Test
    fun failureAndStaleResultsCannotChangeTheScene() {
        val failed = begin()
        assertTrue(state.isRunning)
        assertNull(state.animation)
        assertNull(state.begin {})
        failed.fail()
        assertFalse(state.isRunning)
        val pending = begin()
        failed.succeed()
        state.cancel()
        val accepted = begin()
        pending.succeed()
        failed.fail()
        assertNull(state.animation)
        assertEquals(0, changes)
        accepted.succeed()
        assertNotNull(state.animation)
    }

    @Test
    fun handoffHappensOnceAcrossRepeatedFramesAndResults() {
        val request = begin()
        request.succeed()
        val turn = assertNotNull(state.animation)
        assertEquals(GlassSweepOrigin.Top, turn.origin)
        state.advance(turn, 0.1f)
        assertEquals(0, changes)
        assertNull(state.begin {})
        request.fail()
        state.advance(turn, GatherFraction)
        assertEquals(1, changes)
        request.succeed()
        state.advance(turn, 0.75f)
        state.advance(turn, 0.25f)
        assertEquals(0.75f, state.progress)
        assertNull(state.begin {})
        state.advance(turn, 1f)
        state.advance(turn, 1f)
        assertEquals(1, changes)
        assertFalse(state.isRunning)
        assertEquals(0f, state.progress)
    }

    @Test
    fun detachInvalidatesBothWorkAndAnimationWithoutReplay() {
        assertFailsWith<IllegalStateException> { state.attach { true } }
        val pending = begin()
        state.detach()
        assertNull(state.begin {})
        state.attach { true }
        pending.succeed()
        begin().succeed()
        val interrupted = assertNotNull(state.animation)
        state.advance(interrupted, 0.08f)
        state.detach()
        state.attach { true }
        state.advance(interrupted, 1f)
        assertEquals(0, changes)
        begin().succeed()
        val delivered = assertNotNull(state.animation)
        state.advance(delivered, 0.5f)
        state.detach()
        state.advance(delivered, 1f)
        assertEquals(1, changes)
        assertFalse(state.isRunning)
    }

    @Test
    fun immediateSuccessRejectsReentryAndRespectsExplicitReplacement() {
        val first = assertNotNull(state.begin {
            changes++
            assertNull(state.begin {})
            state.cancel()
            begin()
        })
        animate = false
        first.succeed()
        first.succeed()
        assertEquals(1, changes)
        assertTrue(state.isRunning)
        state.cancel()
        begin().succeed()
        assertEquals(2, changes)
        assertFalse(state.isRunning)
    }

    @Test
    fun callbackFailureDoesNotLockTheHostOrRetry() {
        val request = assertNotNull(state.begin { error("Navigation failed") })
        animate = false
        assertFailsWith<IllegalStateException> { request.succeed() }
        request.succeed()
        begin().succeed()
        assertEquals(1, changes)
    }

    @Test
    fun everyOriginKeepsItsOwnPalette() {
        assertFailsWith<IllegalArgumentException> { GlassSweepColors(light = Color.Unspecified) }
        val colors = GlassSweepColors(vivid = Color.Magenta)
        for (origin in GlassSweepOrigin.entries) {
            assertNotNull(state.begin(origin, colors) { changes++ }).succeed()
            val turn = assertNotNull(state.animation)
            assertEquals(origin, turn.origin)
            assertEquals(colors, turn.colors)
            state.advance(turn, 1f)
        }
        assertEquals(5, changes)
    }
}
