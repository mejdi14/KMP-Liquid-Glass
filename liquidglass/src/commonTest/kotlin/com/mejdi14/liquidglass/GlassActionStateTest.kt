package com.mejdi14.liquidglass

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class GlassActionStateTest {
    private val state = GlassActionState()
    private val labels = GlassActionLabels("Send", "Sending", "Sent", "Offline, retry")

    @Test
    fun rejectsReentryUntilFailureOrReset() {
        assertEquals("Send", labels[state.status])
        val first = assertNotNull(state.begin())
        assertNull(state.begin())
        assertEquals("Sending", labels[state.status])
        first.fail()
        first.succeed()
        assertEquals("Offline, retry", labels[state.status])
        val retry = assertNotNull(state.begin())
        first.fail()
        assertNull(state.begin())
        retry.succeed()
        retry.fail()
        assertEquals("Sent", labels[state.status])
        assertNull(state.begin())
        state.reset()
        assertEquals("Send", labels[state.status])
        assertNotNull(state.begin())
    }

    @Test
    fun resetInvalidatesResultsEvenDuringNextAttempt() {
        val stale = assertNotNull(state.begin())
        state.reset()
        stale.fail()
        assertEquals(GlassActionStatus.Idle, state.status)
        val current = assertNotNull(state.begin())
        stale.succeed()
        assertEquals(GlassActionStatus.Pending, state.status)
        current.fail()
        state.reset()
        assertEquals(GlassActionStatus.Idle, state.status)
    }

    @Test
    fun rejectsSilentStatus() {
        assertFailsWith<IllegalArgumentException> { labels.copy(pending = " ") }
    }
}
