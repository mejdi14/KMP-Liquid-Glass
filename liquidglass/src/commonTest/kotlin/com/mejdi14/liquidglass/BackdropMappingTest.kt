package com.mejdi14.liquidglass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class BackdropMappingTest {
    private fun mapping(
        origin: Offset = Offset.Zero,
        xUnit: Offset = Offset(1f, 0f),
        yUnit: Offset = Offset(0f, 1f),
        lens: IntSize = IntSize(20, 10),
        source: IntSize = IntSize(100, 80),
        padding: Int = 0,
    ) = backdropMapping(origin, xUnit, yUnit, lens, source, padding)

    @Test
    fun identityPreservesPhysicalPixels() {
        val result = assertNotNull(mapping())
        assertEquals(Rect(0f, 0f, 20f, 10f), result.sourceBounds)
        assertEquals(Offset(4.5f, 8.5f), result.sourceAt(Offset(4.5f, 8.5f)))
    }

    @Test
    fun sourceScrollAndLensMotionHaveOppositeEffects() {
        val source = Offset(5f, 10f)
        val lens = Offset(25.5f, 20f)
        val scroll = Offset(0f, -3.25f)
        val local = Offset(2f, 1f)
        fun sample(origin: Offset) = assertNotNull(mapping(origin)).sourceAt(local)

        assertEquals(Offset(22.5f, 11f), sample(source - lens))
        assertEquals(Offset(22.5f, 14.25f), sample(source + scroll - lens))
        assertEquals(Offset(22.5f, 7.75f), sample(source - (lens + scroll)))
    }

    @Test
    fun mirroredNonuniformScaleTransformsPaddingWithTheLens() {
        val result = assertNotNull(
            mapping(Offset(60f, -10f), Offset(-2f, 0f), Offset(0f, 0.5f), padding = 2),
        )
        assertEquals(Offset(25f, 30f), result.sourceAt(Offset(10f, 5f)))
        assertEquals(Rect(19f, 16f, 31f, 44f), result.sourceBounds)
        assertEquals(IntSize(24, 14), result.inputSize)
    }

    @Test
    fun rotatedBoundsIncludeAllFourCorners() {
        val result = assertNotNull(mapping(Offset(0f, -40f), Offset(1f, 1f), Offset(-1f, 1f)))
        assertEquals(Rect(20f, 10f, 35f, 25f), result.sourceBounds)
        assertEquals(Offset(27.5f, 17.5f), result.sourceAt(Offset(10f, 5f)))
    }

    @Test
    fun clippingKeepsFullInputAndDoesNotClampSamplePositions() {
        val result = assertNotNull(mapping(Offset(3f, -76f), padding = 4))
        assertEquals(IntSize(28, 18), result.inputSize)
        assertEquals(Rect(0f, 72f, 21f, 80f), result.sourceBounds)
        assertEquals(Offset(-3f, 76f), result.sourceAt(Offset.Zero))
    }

    @Test
    fun overlapInPaddingAloneStillSuppliesSamples() {
        val origin = Offset(-102f, -10f)
        assertNull(mapping(origin, padding = 2))
        val result = assertNotNull(mapping(origin, padding = 3))
        assertEquals(Rect(99f, 7f, 100f, 23f), result.sourceBounds)
    }

    @Test
    fun invalidDimensionsOrTransformsSuppressReplay() {
        assertNull(mapping(lens = IntSize(0, 10)))
        assertNull(mapping(source = IntSize(5, 0)))
        assertNull(mapping(padding = -1))
        assertNull(mapping(padding = Int.MAX_VALUE))
        assertNull(mapping(origin = Offset.Unspecified))
        assertNull(mapping(yUnit = Offset(0f, Float.POSITIVE_INFINITY)))
        assertNull(mapping(xUnit = Offset.Zero))
        assertNull(mapping(xUnit = Offset(1f, 2f), yUnit = Offset(-2f, -4f)))
    }
}
