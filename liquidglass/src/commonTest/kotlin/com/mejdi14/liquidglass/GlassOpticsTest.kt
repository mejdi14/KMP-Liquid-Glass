package com.mejdi14.liquidglass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GlassOpticsTest {
    private val extent = Size(160f, 80f)

    @Test
    fun pressureIsBoundedAndCannotGrowSamplingSupport() {
        val lens = GlassMaterial.Hybrid.resolve(extent, 2f)
        for (invalid in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertTrue(lens === lens.withPress(extent, GlassPress(progress = invalid)))
        }
        val centered = lens.withPress(extent, GlassPress())
        assertEquals(Offset(80f, 40f), centered.pressPosition)
        val edge = lens.withPress(extent, GlassPress(Offset(-10f, 90f), 2f))
        assertEquals(Offset(0f, 80f), edge.pressPosition)
        assertEquals(1f, edge.pressProgress)
        assertEquals(lens.paddingPx, edge.paddingPx)
    }

    @Test
    fun paddingRoundsOnceAfterCombiningBothSampleRadii() {
        val lens = GlassMaterial(refraction = 3.dp, blur = 2.dp).resolve(extent, 1.1f)
        assertEquals(6, lens.paddingPx)
        assertEquals(0, GlassMaterial(refraction = 0.dp).resolve(extent, 2f).paddingPx)
        val tiny = GlassMaterial.Frosted.resolve(Size(7f, 50f), 3f)
        assertEquals(7, tiny.paddingPx)
    }

    @Test
    fun cubicBendFallsOffAcrossTheResolvedBand() {
        val lens = GlassMaterial(edgeWidth = 8.dp, refraction = 4.dp).resolve(extent, 2f)
        assertEquals(8f, lens.bendAtDepth(0f))
        assertEquals(6.75f, lens.bendAtDepth(4f))
        assertEquals(4f, lens.bendAtDepth(8f))
        assertEquals(1.25f, lens.bendAtDepth(12f))
        assertEquals(0f, lens.bendAtDepth(16f))
        assertEquals(0f, lens.bendAtDepth(40f))
        assertEquals(0f, lens.copy(edgeWidth = 0f).bendAtDepth(0f))
        assertEquals(0f, lens.copy(refraction = 0f).bendAtDepth(0f))
    }

    @Test
    fun thickGlassWidensTheBandWithoutMovingTheCenterOrExhaustingPadding() {
        val thin = GlassMaterial.Clear.resolve(extent, 1f)
        val thick = GlassMaterial.Hybrid.copy(edgeWidth = Dp.Infinity).resolve(extent, 1f)
        assertEquals(0f, thin.bendAtDepth(16f))
        assertTrue(thick.bendAtDepth(16f) > 0f)
        assertEquals(0f, thick.bendAtDepth(40f))
        for (depth in 0..40) {
            val bend = thick.bendAtDepth(depth.toFloat())
            assertTrue(bend in 0f..thick.refraction)
            assertTrue(bend + thick.blur <= thick.paddingPx)
        }
    }
}

/** Analytic reference for straight-edge pixel probes, independent of the runtime shader. */
private fun ResolvedGlassMaterial.bendAtDepth(depthPx: Float): Float {
    if (edgeWidth <= 0f) return 0f
    val t = (1f - depthPx / edgeWidth).coerceIn(0f, 1f)
    return refraction * t * t * (3f - 2f * t)
}
