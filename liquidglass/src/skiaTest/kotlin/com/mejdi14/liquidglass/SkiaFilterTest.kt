package com.mejdi14.liquidglass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.skiaImageFilter
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.impl.use
import org.jetbrains.skia.Color as Pixel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal class SkiaFilterTest {
    private val size = Size(192f, 96f)
    private val clear = GlassMaterial(
        cornerRadius = 24.dp, edgeWidth = 31.dp, refraction = 16.dp,
        tint = Color.Transparent, highlight = 0f,
    ).resolve(size, 1f)

    @Test
    fun pressFlattensOnlyTheNearRimAndRetainsProgramIsolation() {
        val pressed = clear.withPress(size, GlassPress(Offset(176f, 48f)))
        render(pressed) { pixels ->
            // The right sample no longer reaches x=200. The opposite edge stays untouched.
            assertEquals(Pixel.BLUE, pixels.getColor(192, 64))
            assertTrue(Pixel.getR(pixels.getColor(16, 64)) in 251..255)
        }
        render(clear) { assertEquals(Pixel.RED, it.getColor(192, 64)) }
    }

    @Test
    fun compilerFailureAllowsFallback() {
        assertNull(compileSkiaProgram("invalid shader"))
    }

    @Test
    fun cacheFollowsSizeAndResolvedMaterialAndClosesOnRelease() {
        val effect = SkiaGlassEffect()
        val first = checkNotNull(effect.bind(size, clear))
        assertSame(first, effect.bind(size, clear.copy()))
        val second = checkNotNull(effect.bind(Size(180f, 96f), clear))
        assertTrue(first.skiaImageFilter.isClosed)
        val third = checkNotNull(effect.bind(Size(180f, 96f), clear.copy(blur = 8f)))
        assertTrue(second.skiaImageFilter.isClosed)
        assertFalse(third.skiaImageFilter.isClosed)
        effect.release()
        effect.release()
        assertTrue(third.skiaImageFilter.isClosed)
    }

    @Test
    fun filterDisplacesPaddedInputAndMasksPremultipliedOutput() {
        render(clear) { pixels ->
            assertEquals(Pixel.TRANSPARENT, pixels.getColor(16, 16))
            assertTrue(Pixel.getA(pixels.getColor(22, 23)) in 1..254)
            assertEquals(Pixel.BLUE, pixels.getColor(112, 64))
            // 15.5 px into a 31 px band, x=192 reads the red line at x=200.
            assertEquals(Pixel.RED, pixels.getColor(192, 64))
            // Depth 0.5 displaces by 15.988 px. Linear sampling mixes ~1.2% blue into red.
            val left = pixels.getColor(16, 64)
            assertTrue(Pixel.getR(left) in 251..255 && Pixel.getB(left) in 0..4)
        }
        render(clear.copy(refraction = 8f, blur = 8f)) { pixels ->
            assertTrue(Pixel.getR(pixels.getColor(196, 64)) in 1..254)
            assertEquals(Pixel.BLUE, pixels.getColor(112, 64))
        }
        render(clear.copy(tint = Color.Red.copy(alpha = 0.5f)), transparent = true) { pixels ->
            val tint = pixels.getColor(112, 64)
            assertTrue(Pixel.getA(tint) in 127..128)
            assertEquals(255, Pixel.getR(tint))
            assertEquals(0, Pixel.getB(tint))
        }
    }

    private fun render(material: ResolvedGlassMaterial, transparent: Boolean = false, inspect: (Bitmap) -> Unit) {
        val effect = SkiaGlassEffect()
        try {
            Bitmap().use { pixels ->
                check(pixels.allocN32Pixels(224, 128))
                pixels.erase(Pixel.TRANSPARENT)
                Paint().use { paint ->
                    paint.imageFilter = checkNotNull(effect.bind(size, material)).skiaImageFilter
                    Canvas(pixels).use { canvas ->
                        canvas.saveLayer(null, paint)
                        canvas.clear(if (transparent) Pixel.TRANSPARENT else Pixel.BLUE)
                        Paint().use { red ->
                            red.color = Pixel.RED
                            for (x in listOf(0f, 200f)) canvas.drawRect(Rect.makeXYWH(x, 0f, 1f, 128f), red)
                        }
                        canvas.restore()
                    }
                }
                inspect(pixels)
            }
        } finally {
            effect.release()
        }
    }
}
