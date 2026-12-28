package com.mejdi14.liquidglass

import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.geometry.Offset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class GlassInteractionsTest {
    @Test
    fun onlyTheCurrentPressCanEndItsFeedback() {
        val state = GlassInteractions()
        val left = PressInteraction.Press(Offset(10f, 20f))
        val right = PressInteraction.Press(Offset(85f, 22f))
        state.accept(left)
        state.accept(PressInteraction.Release(left))
        assertNull(state.press)
        assertEquals(left.pressPosition, state.position)
        state.accept(right)
        state.accept(PressInteraction.Cancel(left))
        assertSame(right, state.press)
        assertEquals(right.pressPosition, state.position)
        state.accept(PressInteraction.Cancel(right))
        assertNull(state.press)
    }

    @Test
    fun keyboardFocusAndHoverAreIndependentOfPressureAndEachOther() {
        val state = GlassInteractions()
        val focus = FocusInteraction.Focus()
        val enter = HoverInteraction.Enter()
        val key = PressInteraction.Press(Offset.Unspecified)
        state.accept(focus)
        assertFalse(state.hovered)
        state.accept(key)
        state.accept(enter)
        state.accept(PressInteraction.Release(key))
        assertTrue(state.focused)
        assertTrue(state.hovered)
        state.accept(HoverInteraction.Exit(enter))
        assertFalse(state.hovered)
        assertTrue(state.focused)
        state.accept(FocusInteraction.Unfocus(focus))
        assertFalse(state.focused)
    }
}
