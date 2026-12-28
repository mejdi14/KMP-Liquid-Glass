package com.mejdi14.liquidglass

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GlassToastStateTest {
    @Test
    fun arrivalsAreNewestFirstAndOverflowEvictsOnlyTheOldestInThisHost() {
        val host = GlassToastState(capacity = 2)
        val other = GlassToastState()
        other.show("Separate window")
        val first = host.show("Syncing", pending = true)
        val second = host.show("Saved")
        val third = host.show("Sent")
        assertEquals(listOf(third, second), host.entries.map { it.id })
        assertFalse(host.update(first, "Done"))
        assertFalse(host.dismiss(first))
        host.dismissAll()
        assertEquals(0, host.size)
        assertTrue(host.show("New") > third)
        assertEquals("Separate window", other.entries.single().message)
    }

    @Test
    fun completingPendingWorkPreservesPositionAndInvalidatesPreviousCallbacks() {
        val state = GlassToastState()
        val id = state.show("Saving", 10, pending = true, action = GlassToastAction("Cancel") { error("stale") })
        val before = state.entries.single()
        state.show("Second")
        assertTrue(state.update(id, "Saved"))
        state.activate(before)
        assertFalse(state.remove(before))
        val after = state.entries.last()
        assertEquals(id, after.id)
        assertEquals("Saved", after.message)
        assertFalse(after.pending)
        assertNull(after.action)
        assertEquals(5_000L, after.durationMillis)
        assertTrue(state.dismiss(id))
        assertFalse(state.dismiss(id))
        assertFalse(state.update(id, "Late result"))
    }

    @Test
    fun expiredActionIsInertAndLiveActionIsConsumedBeforeReentry() {
        val state = GlassToastState()
        var calls = 0
        val undo = GlassToastAction("Undo") {
            assertEquals(0, state.size)
            calls++
            state.show("Restored")
        }
        state.show("Archived", action = undo)
        val expired = state.entries.single()
        assertTrue(state.remove(expired))
        state.activate(expired)
        assertEquals(0, calls)
        state.show("Archived", action = undo)
        val active = state.entries.single()
        state.activate(active)
        state.activate(active)
        assertEquals(1, calls)
        assertEquals("Restored", state.entries.single().message)
    }

    @Test
    fun invalidContentCannotDisplaceAnExistingEntry() {
        assertFailsWith<IllegalArgumentException> { GlassToastState(0) }
        assertFailsWith<IllegalArgumentException> { GlassToastAction(" ") {} }
        val state = GlassToastState(1)
        val id = state.show("Keep", Long.MAX_VALUE)
        assertFailsWith<IllegalArgumentException> { state.show("") }
        assertFailsWith<IllegalArgumentException> { state.update(id, "Done", 0) }
        assertEquals(id, state.entries.single().id)
        assertEquals(Long.MAX_VALUE, state.entries.single().durationMillis)
    }
}
