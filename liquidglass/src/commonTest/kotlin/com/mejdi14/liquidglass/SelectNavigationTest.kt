package com.mejdi14.liquidglass

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class SelectNavigationTest {
    private val rows = listOf(
        GlassSelectOption(1, "Bay", group = "North"),
        GlassSelectOption(2, "Brook", enabled = false),
        GlassSelectOption(3, "Bay", group = "South"),
        GlassSelectOption(4, "Bridge"),
        GlassSelectOption(5, "École"),
    )
    private val navigation = SelectNavigation<Int>()

    @Test
    fun noSelectionAndDuplicateLabelsUseStableKeys() {
        val choices = SelectChoices(rows, null)
        assertNull(choices.selected)
        navigation.open(choices)
        assertEquals(1, navigation.highlighted)
        navigation.move(choices, true)
        assertEquals(3, navigation.highlighted)
        assertNull(choices.selectedKey)
        assertNull(navigation.activate(choices, 2))
        assertEquals(3, navigation.activate(choices, navigation.highlighted))
        assertNull(navigation.activate(choices, 3))
        assertFailsWith<IllegalArgumentException> { SelectChoices(rows + rows.first(), null) }
    }

    @Test
    fun dismissalAndReactivationNeverChangeSelection() {
        val choices = SelectChoices(rows, 3)
        navigation.open(choices)
        navigation.move(choices, false)
        navigation.dismiss()
        assertNull(navigation.activate(choices, 1))
        navigation.open(choices)
        assertEquals(3, navigation.highlighted)
        assertNull(navigation.activate(choices, 3))
        assertNull(navigation.highlighted)
    }

    @Test
    fun movementWrapsAndSkipsDisabledEvenAtEdges() {
        val choices = SelectChoices(rows, 2)
        assertEquals("Brook", choices.selected?.label)
        navigation.open(choices, last = true)
        assertEquals(5, navigation.highlighted)
        navigation.move(choices, true)
        assertEquals(1, navigation.highlighted)
        navigation.move(choices, false)
        assertEquals(5, navigation.highlighted)
        navigation.move(choices, true, edge = true)
        assertEquals(1, navigation.highlighted)
        navigation.move(choices, false, edge = true)
        assertEquals(5, navigation.highlighted)
    }

    @Test
    fun mutationReconcilesByKeyAndExternalUpdatesWin() {
        val choices = SelectChoices(rows, 1)
        navigation.open(choices)
        navigation.move(choices, true)
        navigation.reconcile(SelectChoices(rows.reversed(), 1))
        assertEquals(3, navigation.highlighted)
        navigation.reconcile(SelectChoices(rows.filterNot { it.key == 3 }, 1))
        assertEquals(1, navigation.highlighted)
        navigation.reconcile(SelectChoices(rows, 4))
        assertEquals(4, navigation.highlighted)
        navigation.reconcile(SelectChoices(rows, 99))
        assertEquals(1, navigation.highlighted)
        navigation.reconcile(SelectChoices(rows.map { it.copy(enabled = false) }, null))
        assertNull(navigation.highlighted)
        navigation.open(SelectChoices(emptyList(), null))
        assertNull(navigation.highlighted)
    }

    @Test
    fun prefixSearchCyclesTimesOutAndResetsBetweenSessions() {
        val choices = SelectChoices(rows, 5)
        navigation.open(choices)
        navigation.type(choices, 'B', 0)
        assertEquals(1, navigation.highlighted)
        navigation.type(choices, 'b', 60)
        assertEquals(3, navigation.highlighted)
        navigation.type(choices, 'r', 120)
        assertEquals(4, navigation.highlighted)
        navigation.type(choices, 'x', 160)
        assertEquals(4, navigation.highlighted)
        navigation.type(choices, 'é', 761)
        assertEquals(5, navigation.highlighted)
        navigation.dismiss()
        navigation.open(choices)
        navigation.type(choices, 'b', 780)
        assertEquals(1, navigation.highlighted)
    }
}
