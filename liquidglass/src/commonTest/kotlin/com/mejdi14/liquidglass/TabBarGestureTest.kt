package com.mejdi14.liquidglass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TabBarGestureTest {
    private val tabs = listOf(GlassTab(1, "Map"), GlassTab(2, "Log", false), GlassTab(3, "Saved"))
    private val gesture = TabBarGesture(tabs, 1) { Rect(80f * (it - 1), 0f, 80f * it, 56f) }
    private val first = Offset(40f, 28f)
    private val disabled = Offset(120f, 28f)
    private val last = Offset(200f, 28f)

    @Test
    fun onlyAValidReleaseCanNavigateOnce() {
        assertFalse(gesture.press(disabled))
        assertNull(gesture.release(last))
        assertTrue(gesture.press(first))
        gesture.drag(disabled, 240f)
        assertNull(gesture.preview?.key)
        gesture.drag(last, 240f)
        assertEquals(3, gesture.preview?.key)
        assertEquals(3, gesture.release(last))
        assertNull(gesture.preview)
        assertNull(gesture.release(last))
    }

    @Test
    fun cancelledReselectedAndInvalidReleasesStaySilent() {
        gesture.press(last)
        gesture.cancel()
        assertNull(gesture.release(last))
        for (point in listOf(first, disabled, Offset(200f, -1f), Offset(240f, 28f))) {
            gesture.press(last)
            assertNull(gesture.release(point))
            assertNull(gesture.preview)
        }
    }

    @Test
    fun bothPhysicalEndsResistAndReturningInsideRestoresAValidTarget() {
        for (side in listOf(-1, 1)) {
            gesture.press(first)
            fun pull(distance: Float): Float {
                val edge = if (side < 0) 0f else 240f
                gesture.drag(Offset(edge + side * distance, 28f), 240f)
                val held = requireNotNull(gesture.preview)
                assertEquals(if (side < 0) first.x else last.x, held.lens.center.x)
                return held.pull * side
            }
            val near = pull(20f)
            val far = pull(40f)
            assertTrue(near > 0 && far > near && far < near * 2 && pull(4000f) < 40f)
            gesture.drag(last, 240f)
            assertEquals(0f, gesture.preview?.pull)
            assertEquals(3, gesture.release(last))
        }
    }
}
