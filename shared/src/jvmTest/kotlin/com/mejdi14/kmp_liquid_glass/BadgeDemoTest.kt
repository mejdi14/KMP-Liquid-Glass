package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class BadgeDemoTest {
    @Test
    fun onlyBadgeInkMovesAndTheGalleryCanStopIt() {
        ImageComposeScene(800, 820) { GalleryApp("badge") }.use { scene ->
            scene.frame(0)
            scene.frame(16, "badge")
            scene.node("Skia SkSL")
            val title = scene.node("Coral Bay").boundsInRoot
            fun sample(ms: Long) = scene.render(ms * 1_000_000L).use { image ->
                val badge = scene.node("Live", action = false).boundsInRoot
                Bitmap.makeFromImage(image).use { pixels ->
                    fun strip(x: Float, y: Float, width: Float) = buildList {
                        for (row in y.toInt() - 3..y.toInt() + 3) {
                            for (column in x.toInt() until (x + width).toInt()) {
                                add(pixels.getColor(column, row))
                            }
                        }
                    }
                    strip(title.left, title.center.y, title.width) to
                        strip(badge.left, badge.center.y, badge.width)
                }
            }
            val initial = sample(32)
            scene.frame(608, "badge-moving")
            val moving = sample(624)
            assertEquals(initial.first, moving.first)
            assertNotEquals(initial.second, moving.second)

            scene.click("Ocean")
            scene.frame(640)
            scene.click("Fast")
            scene.frame(656)
            scene.frame(672)
            scene.frame(1088, "badge-ocean")
            assertTrue(scene.node("Ocean").config[SemanticsProperties.Selected])
            assertTrue(scene.node("Fast").config[SemanticsProperties.Selected])
            assertNotEquals(sample(1104).second, sample(1296).second)

            scene.click("Still")
            for (ms in 1312L..2112L step 16) scene.frame(ms)
            assertEquals(sample(2128), sample(2400))
            assertFalse(scene.hasInvalidations())
            scene.click("Normal")
            scene.frame(2416)
            scene.click("Reduce motion")
            for (ms in 2432L..3232L step 16) scene.frame(ms)
            scene.frame(3248, "badge-reduced")
            assertTrue(scene.node("Normal").config[SemanticsProperties.Selected])
            assertEquals(sample(3264), sample(3920))
            assertFalse(scene.hasInvalidations())

            scene.click("Reduce motion")
            scene.frame(3936)
            scene.click("Force fallback")
            scene.frame(3952)
            scene.frame(3968)
            scene.frame(4592, "badge-forced")
            scene.node("Compose fallback · forced")
            assertNotEquals(sample(4608).second, sample(5056).second)
        }
    }

    @Test
    fun compactForecastKeepsTheBadgeAndControlsInBounds() {
        ImageComposeScene(360, 1200, Density(1f, 1.3f)) { GalleryApp("badge") }.use { scene ->
            scene.frame(0)
            scene.frame(16, "badge-compact")
            val title = scene.node("Coral Bay").boundsInRoot
            val badge = scene.node("Live", action = false).boundsInRoot
            assertTrue(badge.width > 0 && badge.left >= 40f && badge.right <= 320f)
            assertTrue(title.right <= badge.left || title.bottom <= badge.top)
            val speed = scene.node("Normal", action = true).boundsInRoot
            assertTrue(speed.height >= 48f && speed.bottom < 1200f)
        }
    }
}
