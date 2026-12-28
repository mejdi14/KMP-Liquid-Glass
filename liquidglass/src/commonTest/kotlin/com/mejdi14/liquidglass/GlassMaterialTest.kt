package com.mejdi14.liquidglass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GlassMaterialTest {
    private val bounds = Size(240f, 160f)

    @Test
    fun defaultsMatchClear() {
        assertEquals(GlassMaterial.Clear, GlassMaterial())
        val clear = GlassMaterial.Clear.resolve(bounds, 1f)
        assertEquals(24f, clear.cornerRadius)
        assertEquals(16f, clear.edgeWidth)
        assertEquals(15f, clear.refraction)
        assertEquals(0f, clear.blur)
        assertEquals(Color(0x24FFFFFF), clear.tint)
        assertEquals(0.9f, clear.highlight)
        assertEquals(-0.707107f, clear.lightDirection.x, 0.000001f)
        assertEquals(-0.707107f, clear.lightDirection.y, 0.000001f)
    }

    @Test
    fun densityScalesOnlyDistancesWithoutRounding() {
        val material = GlassMaterial.Hybrid.copy(lightDirection = Offset(3f, -4f))
        val pixels = material.resolve(bounds, 1.25f)
        assertEquals(30f, pixels.cornerRadius)
        assertEquals(26.25f, pixels.edgeWidth)
        assertEquals(21.25f, pixels.refraction)
        assertEquals(5f, pixels.blur)
        assertEquals(material.tint, pixels.tint)
        assertEquals(material.highlight, pixels.highlight)
        assertEquals(Offset(0.6f, -0.8f), pixels.lightDirection)
    }

    @Test
    fun invalidBoundsSuppressDistances() {
        val sizes = listOf(
            Size.Zero,
            Size.Unspecified,
            Size(-1f, 16f),
            Size(32f, 0f),
            Size(20f, Float.POSITIVE_INFINITY),
            Size(Float.NaN, 20f),
        )
        for (size in sizes) {
            GlassMaterial.Frosted.resolve(size, 2f).assertDistances(0f)
        }
    }

    @Test
    fun distancesStayInsideTheLensEvenOnOverflow() {
        val material = GlassMaterial.Frosted.copy(cornerRadius = Dp.Infinity, blur = Float.MAX_VALUE.dp)
        material.resolve(Size(7f, 40f), 2f).assertDistances(3.5f)
        material.resolve(Size(40f, 7f), 2f).assertDistances(3.5f)
    }

    @Test
    fun malformedInputsResolveToSafeValues() {
        val invalid = GlassMaterial(
            cornerRadius = Dp.Unspecified,
            edgeWidth = (-1).dp,
            refraction = Float.NEGATIVE_INFINITY.dp,
            blur = Dp.Unspecified,
            tint = Color.Unspecified,
            highlight = Float.NaN,
        ).resolve(bounds, 2f)
        invalid.assertDistances(0f)
        assertEquals(Color.Transparent, invalid.tint)
        assertEquals(0f, invalid.highlight)
        assertEquals(0f, GlassMaterial(highlight = -1f).resolve(bounds, 1f).highlight)
        assertEquals(1f, GlassMaterial(highlight = 2f).resolve(bounds, 1f).highlight)
        for (density in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertEquals(GlassMaterial().resolve(bounds, 1f), GlassMaterial().resolve(bounds, density))
        }
    }

    @Test
    fun malformedLightsUseTheDefaultAndLargeVectorsRemainDirectional() {
        val default = GlassMaterial().resolve(bounds, 1f).lightDirection
        for (light in listOf(Offset.Zero, Offset.Unspecified, Offset(Float.POSITIVE_INFINITY, 1f))) {
            val direction = GlassMaterial(lightDirection = light).resolve(bounds, 1f).lightDirection
            assertEquals(default, direction)
        }
        val large = GlassMaterial(lightDirection = Offset(Float.MAX_VALUE, Float.MAX_VALUE))
        assertEquals(-default, large.resolve(bounds, 1f).lightDirection)
    }

    @Test
    fun customizingAndResolvingOneLensLeavesTheOthersAlone() {
        val presets = listOf(GlassMaterial.Clear, GlassMaterial.Frosted, GlassMaterial.Hybrid, GlassMaterial.Tinted)
        for (preset in presets) {
            val original = preset.resolve(bounds, 2f)
            val other = preset.copy(refraction = 0.dp, tint = Color.Red).resolve(bounds, 1f)
            assertEquals(0f, other.refraction)
            assertEquals(Color.Red, other.tint)
            assertTrue(original.refraction > 0f)
            assertEquals(original, preset.resolve(bounds, 2f))
        }
    }

    private fun ResolvedGlassMaterial.assertDistances(expected: Float) {
        assertEquals(expected, cornerRadius)
        assertEquals(expected, edgeWidth)
        assertEquals(expected, refraction)
        assertEquals(expected, blur)
    }
}
