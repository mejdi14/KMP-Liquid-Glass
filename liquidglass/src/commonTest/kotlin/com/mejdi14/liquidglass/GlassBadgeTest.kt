package com.mejdi14.liquidglass

import kotlin.test.Test
import kotlin.test.assertEquals

class GlassBadgeTest {
    @Test
    fun staticPoliciesOverrideSpeedAndRecoverOnTheNextUpdate() {
        for (rate in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertEquals(0f, badgeSpeed(rate, reducedMotion = false, fits = true))
        }
        assertEquals(0f, badgeSpeed(0.4f, reducedMotion = false, fits = false))
        assertEquals(0f, badgeSpeed(0.4f, reducedMotion = true, fits = true))
        assertEquals(0.4f, badgeSpeed(0.4f, reducedMotion = false, fits = true))
        assertEquals(4f, badgeSpeed(Float.MAX_VALUE, reducedMotion = false, fits = true))
    }

    @Test
    fun elapsedTimeWrapsIndependentlyOfFrameRateAndRetainsPhaseAcrossSpeedChanges() {
        val half = advanceBadge(0.0, 1_000_000_000L, 0.5f)
        assertEquals(0.5, half)
        assertEquals(half, advanceBadge(half, -1L, 1f))
        assertEquals(half, advanceBadge(half, 50_000_000_000L, 0f))
        assertEquals(0.0, advanceBadge(half, 500_000_000L, 1f))
        assertEquals(0.25, advanceBadge(half, 3_750_000_000L, 1f))
        var phase = 0.0
        repeat(75) { phase = advanceBadge(phase, 10_000_000L, 1f) }
        assertEquals(advanceBadge(0.0, 750_000_000L, 1f), phase, 1e-12)
    }
}
