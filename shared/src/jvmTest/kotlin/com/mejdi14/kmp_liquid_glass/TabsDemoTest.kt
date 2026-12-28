package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TabsDemoTest {
    private fun ImageComposeScene.assertTab(label: String, selected: Boolean) {
        val config = node(label, action = true).config
        assertEquals(Role.Tab, config[SemanticsProperties.Role])
        assertEquals(selected, config[SemanticsProperties.Selected])
    }

    @Test
    fun changingTheReadingMovesOnlyItsLensAndPreservesTheTime() {
        ImageComposeScene(800, 820) { GalleryApp("tabs") }.use { scene ->
            scene.frame(0)
            scene.frame(16)
            scene.frame(32, "tabs")
            scene.assertTab("Noon", true)
            scene.assertTab("Air", true)
            scene.node("26 °C")
            val air = scene.node("Air").boundsInRoot
            val water = scene.node("Water").boundsInRoot
            assertTrue(water.width > air.width)

            // Compare the two tracks separately, excluding the changing readout and backend badge.
            fun sample(ms: Long) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    fun row(first: String, last: String): List<Int> {
                        val bounds = scene.node(first).boundsInRoot
                        val end = scene.node(last).boundsInRoot.right.toInt()
                        return buildList {
                            for (y in bounds.top.toInt() until bounds.bottom.toInt()) {
                                for (x in bounds.left.toInt() until end) add(pixels.getColor(x, y))
                            }
                        }
                    }
                    row("Dawn", "Dusk") to row("Air", "Water")
                }
            }

            val idle = sample(33)
            scene.click("Water")
            for (ms in 48L..112L step 16) scene.frame(ms)
            scene.frame(128, "tabs-mid")
            scene.node("Skia SkSL")
            scene.assertTab("Air", false)
            scene.assertTab("Water", true)
            scene.node("22 °C")
            val moving = sample(129)
            assertEquals(idle.first, moving.first)
            assertNotEquals(idle.second, moving.second)
            for (ms in 144L..1248L step 16) scene.frame(ms)
            scene.frame(1264, "tabs-settled")
            val settled = sample(1265)
            assertEquals(idle.first, settled.first)
            assertNotEquals(idle.second, settled.second)
            assertNotEquals(moving.second, settled.second)
            assertEquals(water, scene.node("Water").boundsInRoot)
            assertFalse(scene.hasInvalidations())

            scene.click("Force fallback")
            scene.frame(1280)
            scene.frame(1296)
            scene.click("Air")
            for (ms in 1312L..1376L step 16) scene.frame(ms)
            scene.frame(1392, "tabs-forced")
            scene.node("Compose fallback · forced")
            scene.assertTab("Noon", true)
            scene.assertTab("Air", true)
            scene.node("26 °C")
        }
    }

    @Test
    fun compactForecastKeepsBothRowsInteractiveAtLargeText() {
        ImageComposeScene(360, 1200, Density(1f, 1.3f)) { GalleryApp("tabs") }.use { scene ->
            scene.frame(0)
            scene.frame(16, "tabs-compact")
            val dawn = scene.node("Dawn").boundsInRoot
            val water = scene.node("Water").boundsInRoot
            assertTrue(dawn.height >= 48f && water.height >= 48f)
            assertTrue(dawn.left >= 40f && water.right <= 320f && dawn.bottom < water.top)
            scene.click("Dawn")
            scene.frame(32)
            scene.assertTab("Dawn", true)
            scene.node("18 °C")
            scene.click("Water")
            scene.frame(48)
            scene.assertTab("Dawn", true)
            scene.assertTab("Water", true)
            scene.node("20 °C")
        }
    }
}
