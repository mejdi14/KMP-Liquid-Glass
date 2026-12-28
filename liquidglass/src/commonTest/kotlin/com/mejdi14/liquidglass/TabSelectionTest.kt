package com.mejdi14.liquidglass

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TabSelectionTest {
    private val first = GlassTab(4, "Day")
    private val disabled = GlassTab(5, "Week", enabled = false)
    private val middle = GlassTab(8, "Month")
    private val last = GlassTab(10, "Year")
    private val tabs = listOf(first, disabled, middle, last)

    @Test
    fun onlyAnotherEnabledKeyProposesAChange() {
        assertNull(first.proposal(4))
        assertNull(disabled.proposal(null))
        assertNull(disabled.proposal(8))
        assertEquals(4, first.proposal(null))
        assertEquals(4, first.proposal(77))
        assertEquals(4, first.proposal(8))
    }

    @Test
    fun physicalArrowsSkipDisabledWrapAndReverseInRtl() {
        assertEquals(middle, tabs.adjacentTab(4, right = true, rtl = false))
        assertEquals(last, tabs.adjacentTab(4, right = false, rtl = false))
        assertEquals(last, tabs.adjacentTab(4, right = true, rtl = true))
        assertEquals(first, tabs.adjacentTab(10, right = false, rtl = true))
    }

    @Test
    fun navigationUsesCurrentOrderAndNeverGuessesAMissingOrigin() {
        assertEquals(last, tabs.reversed().adjacentTab(4, right = true, rtl = false))
        assertNull(tabs.drop(1).adjacentTab(4, right = true, rtl = false))
        assertNull(tabs.take(2).adjacentTab(4, right = true, rtl = false))
        assertNull(tabs.take(0).adjacentTab(4, right = false, rtl = true))
    }
}
