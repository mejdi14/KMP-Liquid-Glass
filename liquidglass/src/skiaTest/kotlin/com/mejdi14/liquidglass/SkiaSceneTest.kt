package com.mejdi14.liquidglass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.impl.use
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

internal class SkiaSceneTest {
    @Test
    fun twoLiveLensesAcrossDensityOrientationAndRemounts() {
        var visible by mutableStateOf(true)
        var portrait by mutableStateOf(false)
        var scale by mutableStateOf(1)
        var shifted by mutableStateOf(false)
        var preferences by mutableStateOf(GlassPreferences())
        val backends = arrayOfNulls<GlassBackend>(2)
        val bent = GlassMaterial(
            cornerRadius = 16.dp, edgeWidth = 16.dp, refraction = 8.dp,
            tint = Color.Transparent, highlight = 0f,
        )
        ImageComposeScene(384, 384) {
            if (visible) CompositionLocalProvider(LocalDensity provides Density(scale.toFloat())) {
                val area = if (portrait) Modifier.size(96.dp, 192.dp) else Modifier.size(192.dp, 96.dp)
                GlassBackdrop(area, source = {
                    Canvas(Modifier.fillMaxSize()) {
                        val stripe = 16.dp.toPx()
                        repeat(12) { i ->
                            drawRect(
                                if ((i % 2 == 0) != shifted) Color.Red else Color.Blue,
                                Offset(i * stripe, 0f), Size(stripe, size.height),
                            )
                        }
                    }
                }) {
                    Box(Modifier.fillMaxSize().background(Color.Magenta))
                    GlassSurface(
                        Modifier.offset(8.dp, 8.dp).size(80.dp, 48.dp), bent, preferences,
                        onBackendChanged = { backends[0] = it },
                    ) {
                        Box(Modifier.offset(32.dp, 8.dp).size(1.dp, 32.dp).background(Color.Green))
                    }
                    val offset = if (portrait) Modifier.offset(8.dp, 104.dp) else Modifier.offset(104.dp, 8.dp)
                    GlassSurface(
                        offset.size(80.dp, 48.dp), bent.copy(refraction = 0.dp),
                        onBackendChanged = { backends[1] = it },
                    ) {}
                }
            }
        }.use { scene ->
            var frame = 0L
            fun render() = scene.render(frame++ * 16_000_000L)
            fun verify(override: Color? = null, frozen: Boolean = false) {
                render().use { image ->
                    Bitmap.makeFromImage(image).use { pixels ->
                        fun expect(x: Int, y: Int, color: Color) {
                            assertEquals(color.toArgb(), pixels.getColor(x * scale, y * scale), "frame $frame ($x,$y)")
                        }
                        val red = if (shifted) Color.Blue else Color.Red
                        val blue = if (shifted) Color.Red else Color.Blue
                        assertEquals(if (override == null) GlassBackend.SkSL else GlassBackend.Compose, backends[0])
                        assertEquals(GlassBackend.SkSL, backends[1])
                        expect(8, 8, Color.Magenta)
                        expect(17, 32, override ?: red)
                        expect(40, 32, Color.Green)
                        expect(41, 32, override ?: red)
                        expect(48, 32, override ?: blue)
                        if (portrait) expect(17, 128, blue) else expect(113, 32, blue)
                        if (frozen) println("SkSL portrait=$portrait scale=$scale pixels=${pixels.readPixels()!!.contentHashCode()}")
                    }
                }
            }
            verify(frozen = true)
            shifted = true
            verify()
            shifted = false
            portrait = true
            verify(frozen = true)
            scale = 2
            verify(frozen = true)
            preferences = GlassPreferences(forceFallback = true)
            verify(Color.Magenta)
            preferences = GlassPreferences(reducedTransparency = true)
            verify(Color.White)
            preferences = GlassPreferences()
            repeat(32) {
                visible = false
                render().close()
                backends.fill(null)
                visible = true
                verify()
            }
            verify()
            assertFalse(scene.hasInvalidations())
        }
    }
}
