package com.mejdi14.liquidglass

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class AccordionSelectionTest {
    private val a = GlassAccordionItem(1, "A")
    private val b = GlassAccordionItem(2, "B", enabled = false)
    private val c = GlassAccordionItem(3, "C")
    private val items = listOf(a, b, c)

    @Test
    fun singleUsesCurrentOrderAndNeverMutatesTheCallersSelection() {
        val requested = mutableSetOf(3, 42, 1)
        val state = AccordionSelection(items, requested, allowMultiple = false, collapsible = true)
        assertEquals(setOf(1), state.expanded)
        assertEquals(setOf(3), state.toggle(3))
        assertEquals(emptySet(), state.toggle(1))
        assertNull(state.toggle(2))
        assertNull(state.toggle(42))
        assertEquals(setOf(1), state.expanded)
        assertEquals(setOf(3, 42, 1), requested)
        assertEquals(setOf(3), AccordionSelection(items.reversed(), requested, false, true).expanded)
    }

    @Test
    fun multiplePreservesAnExternallyOpenedDisabledItemAndFiltersStaleKeys() {
        val state = AccordionSelection(items, setOf(42, 2, 1), allowMultiple = true, collapsible = true)
        assertEquals(setOf(1, 2), state.expanded)
        assertNull(state.toggle(2))
        assertEquals(setOf(1, 2, 3), state.toggle(3))
        assertEquals(setOf(2), state.toggle(1))
    }

    @Test
    fun requiredSkipsDisabledDefaultsAndOnlyBlocksTheLastClose() {
        for (multiple in listOf(false, true)) {
            val state = AccordionSelection(listOf(b, c, a), setOf(9), multiple, collapsible = false)
            assertEquals(setOf(3), state.expanded)
            assertNull(state.toggle(3))
            assertEquals(if (multiple) setOf(3, 1) else setOf(1), state.toggle(1))
        }
        assertEquals(setOf(3), AccordionSelection(items, setOf(3, 1), true, false).toggle(1))
        assertEquals(emptySet(), AccordionSelection(listOf(b), emptySet(), false, false).expanded)
        assertEquals(emptySet(), AccordionSelection(emptyList(), setOf(9), false, false).expanded)
    }

    @Test
    fun duplicateIdentityIsRejectedBeforeComposition() {
        assertFailsWith<IllegalArgumentException> {
            AccordionSelection(items + a.copy(label = "Copy"), emptySet(), false, true)
        }
    }
}
