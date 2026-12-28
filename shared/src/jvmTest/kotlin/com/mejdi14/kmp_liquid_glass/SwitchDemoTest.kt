package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SwitchDemoTest {
    private val trails = "Walking trails"
    private val ferries = "Ferry routes"

    private fun ImageComposeScene.assertSwitch(label: String, checked: Boolean) {
        val config = node(label, action = true).config
        assertEquals(Role.Switch, config[SemanticsProperties.Role])
        assertEquals(ToggleableState(checked), config[SemanticsProperties.ToggleableState])
    }

    @Test
    fun transitUsesTheSelectedBackendAndLeavesTheOtherSwitchStill() {
        fun transit(forced: Boolean): List<Int> = ImageComposeScene(800, 820) { GalleryApp("switch") }.use { scene ->
            scene.frame(0)
            scene.frame(16)
            if (forced) scene.click("Force fallback")
            scene.frame(32)
            scene.frame(48, if (forced) null else "switch")
            scene.assertSwitch(trails, false)
            scene.assertSwitch(ferries, true)
            val bounds = scene.node(ferries).boundsInRoot

            // Compare just the trailing switches, excluding text, diagnostics and scenery.
            fun sample(ms: Long) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    fun track(label: String): List<Int> {
                        val row = scene.node(label).boundsInRoot
                        val right = row.right.toInt()
                        val y = row.center.y.toInt()
                        return buildList {
                            for (j in y - 20 until y + 20) {
                                for (i in right - 60 until right) add(pixels.getColor(i, j))
                            }
                        }
                    }
                    track(trails) to track(ferries)
                }
            }

            val idle = sample(49)
            scene.click(ferries)
            for (ms in 64L..128L step 16) scene.frame(ms)
            scene.frame(144, if (forced) "switch-forced" else "switch-mid")
            scene.node(if (forced) "Compose fallback · forced" else "Skia SkSL")
            scene.assertSwitch(ferries, false)
            val moving = sample(145)
            assertEquals(idle.first, moving.first)
            assertNotEquals(idle.second, moving.second)
            for (ms in 160L..1248L step 16) scene.frame(ms)
            scene.frame(1264, if (forced) null else "switch-settled")
            val settled = sample(1265)
            assertEquals(idle.first, settled.first)
            assertNotEquals(idle.second, settled.second)
            assertNotEquals(moving.second, settled.second)
            assertEquals(bounds, scene.node(ferries).boundsInRoot)
            assertFalse(scene.hasInvalidations())
            moving.second
        }

        assertNotEquals(transit(forced = false), transit(forced = true))
    }

    @Test
    fun compactMapKeepsIndependentTouchTargetsWithWrappedText() {
        ImageComposeScene(360, 1200, Density(1f, 1.3f)) { GalleryApp("switch") }.use { scene ->
            scene.frame(0)
            scene.frame(16, "switch-compact")
            val first = scene.node(trails).boundsInRoot
            val second = scene.node(ferries).boundsInRoot
            assertTrue(first.height >= 48f && first.bottom < second.top)
            assertTrue(second.height > first.height && second.left >= 40f && second.right <= 320f)
            scene.click(trails)
            scene.frame(32)
            scene.assertSwitch(trails, true)
            scene.assertSwitch(ferries, true)
        }
    }
}
