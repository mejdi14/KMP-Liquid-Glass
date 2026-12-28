package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap

class SurfaceDemoTest {
    @Test
    fun wavesMoveBehindFourFixedLabelsAndDiagnosticsStayReachable() {
        ImageComposeScene(800, 720) { App() }.use { scene ->
            scene.frame(0)
            scene.frame(16, "surface")
            scene.node("Skia SkSL")
            fun labels() = Sample.entries.map { scene.node(it.name).boundsInRoot }
            val idle = labels()
            // Sample the waves through clear glass. Check a solid ink and plate pixel per label.
            fun strip(ms: Long) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    for (rect in idle) {
                        val left = rect.left.toInt()
                        val y = rect.center.y.toInt()
                        val plate = pixels.getColor(left - 4, y)
                        assertTrue((plate shr 16 and 255) >= 230)
                        assertTrue((left until rect.right.toInt()).any { x ->
                            (pixels.getColor(x, y) shr 16 and 255) < 50
                        })
                    }
                    (55..190).map { x -> pixels.getColor(x, 344) }
                }
            }
            val initial = strip(17)
            scene.click("Pan waves")
            scene.frame(32)
            scene.frame(48)
            scene.frame(648, "surface-mid")
            assertEquals(idle, labels())
            val midway = strip(649)
            assertNotEquals(initial, midway)
            scene.frame(1400)
            scene.frame(1600, "surface-settled")
            assertEquals(idle, labels())
            assertNotEquals(midway, strip(1601))
            assertFalse(scene.hasInvalidations())
            scene.click("Show pressure")
            scene.frame(1650)
            scene.frame(2100, "surface-press")
            scene.click("Remove backdrop")
            scene.frame(2150)
            scene.frame(2600, "surface-missing")
            scene.node("Compose fallback")
            strip(2601)
            assertEquals(idle, labels())
            scene.click("Remove backdrop")
            scene.frame(2650)
            scene.frame(3100)
            scene.node("Skia SkSL")
            scene.click("Force fallback")
            scene.frame(3150)
            scene.frame(3600, "surface-forced")
            scene.node("Compose fallback · forced")
            scene.click("Examples")
            scene.frame(3700)
            scene.click("Diagnostics")
            scene.frame(3800)
            scene.frame(3900)
            scene.node("Pan grid")
            scene.node("Compose fallback · forced")
        }
    }

    @Test
    fun compactSurfaceWrapsItsLenses() {
        ImageComposeScene(360, 900, Density(1f, 1.15f)) { App() }.use { scene ->
            scene.frame(0)
            scene.frame(16, "surface-compact")
            val clear = scene.node("Clear").boundsInRoot
            val frosted = scene.node("Frosted").boundsInRoot
            assertEquals(clear.center.y, frosted.center.y)
            assertTrue(scene.node("Hybrid").boundsInRoot.top > clear.bottom)
            assertTrue(scene.node("Tinted").boundsInRoot.left > clear.right)
        }
    }
}
