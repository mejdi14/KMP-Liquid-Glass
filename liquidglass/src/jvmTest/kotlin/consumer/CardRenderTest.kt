package consumer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassCard
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CardRenderTest {
    @Test
    fun stillCardRefractsScrollingStripesAndStopsInvalidatingAtRest() {
        var scroll by mutableIntStateOf(0)
        var recordings = 0
        var material by mutableStateOf(GlassMaterial.Frosted)
        var policy by mutableStateOf(GlassPreferences(reducedMotion = true))
        var backend: GlassBackend? = null
        ImageComposeScene(160, 112) {
            GlassBackdrop(Modifier.fillMaxSize(), source = {
                Canvas(Modifier.fillMaxSize()) {
                    recordings++
                    drawRect(Color.Black)
                    for (x in 0..160 step 20) {
                        drawRect(Color.White, Offset(x.toFloat() - scroll, 0f), Size(10f, size.height))
                    }
                }
            }) {
                // Only a live replay can reveal stripes through this opaque sibling.
                Box(Modifier.fillMaxSize().background(Color.Magenta))
                CompositionLocalProvider(LocalGlassPreferences provides policy) {
                    GlassCard(
                        Modifier.offset(16.dp, 16.dp).size(128.dp, 80.dp),
                        material = material,
                        onBackendChanged = { backend = it },
                    ) {
                        Box(Modifier.size(1.dp, 40.dp).background(Color.Red))
                    }
                }
            }
        }.use { scene ->
            fun frame(ms: Int, expected: GlassBackend = GlassBackend.SkSL, probe: (Bitmap) -> Unit) {
                scene.render(ms * 1_000_000L).use { image ->
                    assertEquals(expected, backend)
                    Bitmap.makeFromImage(image).use { pixels ->
                        assertEquals(Color.Magenta.toArgb(), pixels.getColor(16, 16), "Rounded corner")
                        assertEquals(Color.Red.toArgb(), pixels.getColor(32, 56), "One-pixel foreground")
                        probe(pixels)
                    }
                }
            }
            fun Bitmap.green(x: Int) = getColor(x, 56) shr 8 and 255
            frame(0) {
                assertTrue(it.green(79) > 100 && it.green(80) < 240)
                assertTrue(abs(it.green(79) - it.green(80)) < 60, "Blur softens the stripe boundary")
            }
            material = GlassMaterial.Clear
            frame(16) {
                assertTrue(it.green(79) < 70 && it.green(80) > 240, "Crisp center")
                // At depth 7.5 the 16 dp bevel bends x=23 back into the black stripe near x=15.
                assertTrue(it.green(23) < 70, "Bent rim")
                for (x in listOf(31, 33)) {
                    assertEquals(it.getColor(36, 56), it.getColor(x, 56), "No foreground bleed")
                }
            }
            assertEquals(1, recordings)
            scroll = 10
            for (ms in listOf(32, 48)) frame(ms) {
                assertTrue(it.green(79) > 240 && it.green(80) < 70)
                assertTrue(it.green(23) > 240)
            }
            assertEquals(2, recordings)
            assertFalse(scene.hasInvalidations())
            policy = GlassPreferences(forceFallback = true)
            frame(64, GlassBackend.Compose) {
                assertEquals(it.getColor(79, 56), it.getColor(80, 56), "No stale stripes")
                assertTrue(it.green(79) in 1..100, "Tint over magenta")
            }
        }
    }

    @Test
    fun movingCardOutOfHostDropsOldSourceAndKeepsTransparentParent() {
        var attached by mutableStateOf(true)
        var color by mutableStateOf(Color.Blue)
        var backend: GlassBackend? = null
        val card = movableContentOf { ->
            GlassCard(Modifier.size(100.dp, 80.dp), onBackendChanged = { backend = it }) {
                Box(Modifier.size(12.dp).background(Color.Black))
            }
        }
        ImageComposeScene(100, 80) {
            if (attached) {
                GlassBackdrop(Modifier.fillMaxSize(), source = {
                    Box(Modifier.fillMaxSize().background(color))
                }) { card() }
            } else {
                Box { card() }
            }
        }.use { scene ->
            fun center(ms: Int, expected: GlassBackend) = scene.render(ms * 1_000_000L).use { image ->
                assertEquals(expected, backend)
                Bitmap.makeFromImage(image).use {
                    assertEquals(Color.Black.toArgb(), it.getColor(22, 22))
                    if (!attached) assertEquals(0, it.getColor(0, 0) ushr 24)
                    Color(it.getColor(50, 40))
                }
            }
            val blue = center(0, GlassBackend.SkSL)
            assertTrue(blue.blue > blue.green + 0.1f)
            attached = false
            val detached = center(16, GlassBackend.Compose)
            assertTrue(detached.alpha in 0.1f..0.9f, "Only the translucent veil remains")
            assertTrue(detached.red > 0.95f && detached.green > 0.95f && detached.blue > 0.95f)
            color = Color.Green
            attached = true
            val green = center(32, GlassBackend.SkSL)
            assertTrue(green.green > green.blue + 0.1f)
        }
    }
}
