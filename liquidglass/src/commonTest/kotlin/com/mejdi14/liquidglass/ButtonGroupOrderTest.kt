package com.mejdi14.liquidglass

import androidx.compose.foundation.gestures.Orientation.Horizontal
import androidx.compose.foundation.gestures.Orientation.Vertical
import androidx.compose.ui.input.key.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ButtonGroupOrderTest {
    private val calls = mutableListOf<Int>()
    private val actions = (1..3).map { id ->
        GlassButtonAction(id, "Item $id", enabled = id != 2) { calls.add(id) }
    }

    @Test
    fun keySurvivesReorderThenRemovalUsesItsNewIndexClampedToTheEnd() {
        val reordered = listOf(actions[2], actions[0], actions[1])
        val first = actions.toolbarStop(null)
        assertEquals(ToolbarStop(1, 0), first)
        val moved = reordered.toolbarStop(first)
        assertEquals(ToolbarStop(1, 1), moved)
        val replacement = reordered.filter { it.key != 1 }.toolbarStop(moved)
        assertEquals(ToolbarStop(2, 1), replacement)
        assertEquals(ToolbarStop(3, 0), reordered.take(1).toolbarStop(replacement))
        assertNull(actions.take(0).toolbarStop(first))
        assertEquals(emptyList(), calls)
    }

    @Test
    fun navigationWrapsInPhysicalOrderAndLeavesOtherKeysToTheHost() {
        assertEquals(2, toolbarDestination(Key.DirectionLeft, 0, 3, Horizontal, false))
        assertEquals(1, toolbarDestination(Key.DirectionLeft, 0, 3, Horizontal, true))
        assertEquals(2, toolbarDestination(Key.DirectionRight, 0, 3, Horizontal, true))
        assertEquals(0, toolbarDestination(Key.DirectionDown, 2, 3, Vertical, true))
        assertEquals(2, toolbarDestination(Key.DirectionUp, 0, 3, Vertical, false))
        assertEquals(0, toolbarDestination(Key.MoveHome, 2, 3, Horizontal, true))
        assertEquals(2, toolbarDestination(Key.MoveEnd, 0, 3, Vertical, true))
        assertEquals(0, toolbarDestination(Key.DirectionRight, 0, 1, Horizontal, false))
        assertNull(toolbarDestination(Key.DirectionDown, 0, 3, Horizontal, false))
        assertNull(toolbarDestination(Key.DirectionRight, 0, 3, Vertical, true))
        assertNull(toolbarDestination(Key.Tab, 0, 3, Horizontal, false))
    }

    @Test
    fun disabledActionsKeepTheirStopWithoutInvokingCallbacks() {
        val disabled = actions.map { it.copy(enabled = false) }
        assertEquals(ToolbarStop(1, 0), disabled.toolbarStop(null))
        disabled.forEach { it.activate() }
        actions.reversed().forEach { it.activate() }
        assertEquals(listOf(3, 1), calls)
    }

    @Test
    fun rejectAmbiguousIdentityAndBlankAccessibleNames() {
        assertFailsWith<IllegalArgumentException> { (actions + actions[0]).toolbarStop(null) }
        assertFailsWith<IllegalArgumentException> { actions[1].copy(label = "  ") }
    }
}
