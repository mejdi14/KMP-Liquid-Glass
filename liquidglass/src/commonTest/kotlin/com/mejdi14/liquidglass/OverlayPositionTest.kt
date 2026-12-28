package com.mejdi14.liquidglass

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection.Ltr
import androidx.compose.ui.unit.LayoutDirection.Rtl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OverlayPositionTest {
    private val viewport = IntRect(25, 30, 375, 610)

    @Test
    fun safeCornersFlipAndClampInWindowPixels() {
        for (x in listOf(25, 295)) for (y in listOf(30, 562)) {
            val position = OverlayPosition(IntRect(IntOffset(x, y), IntSize(80, 48)), viewport, 8, 144)
            for (direction in listOf(Ltr, Rtl)) {
                assertEquals(
                    IntOffset(if (x == 25) 25 else 175, if (y == 30) 86 else 404),
                    position.place(IntSize(200, 150), direction),
                )
            }
        }
    }

    @Test
    fun alignTheOppositeEdgeBeforeDriftingAwayFromTheButton() {
        val right = OverlayPosition(IntRect(240, 40, 320, 88), viewport, 8, 144)
        val left = OverlayPosition(IntRect(52, 40, 132, 88), viewport, 8, 144)
        assertEquals(120, right.place(IntSize(200, 80), Ltr).x)
        assertEquals(52, left.place(IntSize(200, 80), Rtl).x)
    }

    @Test
    fun preferBelowMirrorStartAndLimitTallContentUntilKeyboardForcesOverlap() {
        val anchor = IntRect(165, 310, 245, 358)
        val position = OverlayPosition(anchor, viewport, 8, 144)
        assertEquals(272, position.maxHeight)
        assertEquals(IntOffset(165, 366), position.place(IntSize(160, 240), Ltr))
        assertEquals(IntOffset(85, 366), position.place(IntSize(160, 240), Rtl))
        assertEquals(IntOffset(85, 30), position.place(IntSize(160, 272), Rtl))
        val small = OverlayPosition(anchor, IntRect(30, 220, 280, 400), 8, 144)
        assertEquals(180, small.maxHeight)
        assertEquals(IntOffset(30, 220), small.place(IntSize(250, 180), Ltr))
        val zero = OverlayPosition(anchor, IntRect.Zero, 8, 144)
        assertEquals(0, zero.maxHeight)
        assertEquals(IntOffset.Zero, zero.place(IntSize.Zero, Ltr))
    }

    @Test
    fun removingAnOlderOwnerCannotStealFocusFromTheTop() {
        val stack = OverlayStack()
        val older = OverlayEntry {}
        val newer = OverlayEntry {}
        stack.entries.add(older)
        stack.entries.add(newer)
        assertTrue(stack.isTop(newer))
        assertFalse(stack.remove(older))
        assertTrue(stack.isTop(newer))
        assertTrue(stack.remove(newer))
        assertFalse(stack.remove(newer))
        assertTrue(stack.entries.isEmpty())
    }
}
