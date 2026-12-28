package com.mejdi14.liquidglass

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SwitchDragTest {
    @Test
    fun shortDragAndFlickFromSamePositionHaveDifferentOutcomes() {
        val drag = SwitchDrag(0f, 52f, rtl = false)
        drag.move(20f)
        assertNull(drag.proposal(false, 399f))
        assertEquals(true, drag.proposal(false, 400f))
        drag.move(8f)
        assertEquals(true, drag.proposal(false, 0f))
        assertNull(drag.proposal(false, -450f))
    }

    @Test
    fun mirroredMovementAndFlingUseLogicalDirection() {
        val drag = SwitchDrag(1f, 26f, rtl = true)
        drag.move(6.5f)
        assertEquals(0.75f, drag.fraction)
        assertNull(drag.proposal(true, -500f))
        assertEquals(false, drag.proposal(true, 500f))
        drag.move(10f)
        assertEquals(false, drag.proposal(true, 0f))
    }

    @Test
    fun grabbingInFlightAndReversingAtEitherStopHasNoDeadZone() {
        val drag = SwitchDrag(0.5f, 26f, rtl = false)
        drag.move(40f)
        assertEquals(1f, drag.fraction)
        drag.move(-19.5f)
        assertEquals(0.25f, drag.fraction)
        drag.move(-40f)
        assertEquals(0f, drag.fraction)
        drag.move(13f)
        assertEquals(true, drag.proposal(false, 0f))
    }
}
