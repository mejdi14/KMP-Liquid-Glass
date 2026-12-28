package com.mejdi14.liquidglass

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
import kotlin.test.assertIs

internal class BrowserGlassTest {
    @Test
    fun browserPrefersSkSLUnlessTransparencyIsDisabledOrFallbackForced() {
        assertEquals(GlassBackend.SkSL, glassBackend())
        assertEquals(GlassBackend.Compose, glassBackend(GlassPreferences(reducedTransparency = true)))
        assertEquals(GlassBackend.Compose, glassBackend(GlassPreferences(forceFallback = true)))
        assertEquals(GlassBackend.SkSL, glassBackend(GlassPreferences(reducedMotion = true)))
    }

    @Test
    fun verticalRefractionUsesTopLeftPhysicalPixelsAtDoubleDensity() {
        val density = 2f
        val size = Size(48f * density, 32f * density)
        val material = GlassMaterial(
            edgeWidth = 15.5.dp, refraction = 8.dp, tint = Color.Transparent, highlight = 0f,
        ).resolve(size, density)
        val effect = assertIs<SkiaGlassEffect>(createGlassEffect())
        try {
            Bitmap().use { pixels ->
                // The 96 × 64 lens has 16 physical pixels of padding on every side.
                check(pixels.allocN32Pixels(128, 96))
                pixels.erase(Pixel.TRANSPARENT)
                Paint().use { paint ->
                    paint.imageFilter = checkNotNull(effect.bind(size, material)).skiaImageFilter
                    Canvas(pixels).use { canvas ->
                        canvas.saveLayer(null, paint)
                        canvas.clear(Pixel.BLUE)
                        Paint().use { stripe ->
                            stripe.color = Pixel.RED
                            canvas.drawRect(Rect.makeXYWH(0f, 23f, 128f, 1f), stripe)
                            stripe.color = Pixel.GREEN
                            canvas.drawRect(Rect.makeXYWH(0f, 94f, 128f, 2f), stripe)
                        }
                        canvas.restore()
                    }
                }
                assertEquals(Pixel.TRANSPARENT, pixels.getColor(64, 15))
                // Halfway through the 31 px band, row 31 samples 8 px above.
                assertEquals(Pixel.RED, pixels.getColor(64, 31))
                assertEquals(Pixel.BLUE, pixels.getColor(64, 48))
                // The last covered row samples almost 16 px below, inside the padding.
                assertEquals(Pixel.GREEN, pixels.getColor(64, 79))
                assertEquals(Pixel.TRANSPARENT, pixels.getColor(64, 80))
            }
        } finally {
            effect.release()
        }
    }
}
