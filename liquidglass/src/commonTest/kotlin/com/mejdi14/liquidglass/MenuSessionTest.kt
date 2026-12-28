package com.mejdi14.liquidglass

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class MenuSessionTest {
    private val events = mutableListOf<String>()
    private val items = listOf(
        GlassMenuItem(1, "Move", enabled = false) { error("Disabled") },
        GlassMenuItem(2, "Mail") { events.add("mail") },
        GlassMenuItem(3, "Mail") { events.add("copy") },
        GlassMenuItem(4, "Mark read") { events.add("read") },
    )
    private val session = MenuSession(items)

    @Test
    fun navigationWrapsAndPreservesIdentityAcrossEdits() {
        assertEquals(2, session.focused)
        session.move(items, forward = false)
        assertEquals(4, session.focused)
        session.move(items, forward = true)
        session.move(items, forward = true)
        assertEquals(3, session.focused)
        session.reconcile(items.reversed())
        assertEquals(3, session.focused)
        session.reconcile(items.filterNot { it.key == 3 })
        assertEquals(2, session.focused)
        session.reconcile(items.take(1))
        assertNull(session.focused)
        session.move(emptyList(), forward = true)
        session.type(emptyList(), 'a', 0)
        assertNull(session.focused)
        assertEquals(emptyList(), events)
    }

    @Test
    fun repeatedLettersCycleAndLongerPrefixesNarrowWithoutDispatch() {
        session.type(items, 'M', 0)
        assertEquals(3, session.focused)
        session.type(items, 'm', 10)
        assertEquals(4, session.focused)
        session.type(items, 'a', 80)
        session.type(items, 'i', 120)
        assertEquals(2, session.focused)
        session.type(items, 'm', 721)
        assertEquals(3, session.focused)
        assertEquals(emptyList(), events)
    }

    @Test
    fun dispatchChecksLiveRowsAndConsumesBeforeEitherCallback() {
        val dismiss: (GlassMenuDismissReason) -> Unit = {
            events.add(it.name)
            session.dispatch(items, 3) { error("Re-entry") }
        }
        session.dispatch(items, 1, dismiss)
        session.dispatch(items.dropLast(1), 4, dismiss)
        val changed = listOf(items[1].copy(onClick = {
            session.dispatch(items, 4, dismiss)
            events.add("updated")
        }))
        session.dispatch(changed, 2, dismiss)
        session.dispatch(items, 3, dismiss)
        assertEquals(listOf("Command", "updated"), events)
    }

    @Test
    fun closingInvalidatesStaleActionsAndReopeningStartsFresh() {
        session.close()
        session.dispatch(items, 3) { error("Stale command") }
        MenuSession(items).dispatch(items, 2) { events.add(it.name) }
        assertEquals(listOf("Command", "mail"), events)
    }

    @Test
    fun ambiguousIdentityAndMissingNamesAreRejected() {
        assertFailsWith<IllegalArgumentException> { session.reconcile(items + items.first()) }
        assertFailsWith<IllegalArgumentException> { items.first().copy(label = "  ") }
    }
}
