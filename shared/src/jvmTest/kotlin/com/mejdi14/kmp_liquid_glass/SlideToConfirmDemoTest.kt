package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SlideToConfirmDemoTest {
    private fun ImageComposeScene.slide(label: String) =
        semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).single {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
        }

    @Test
    fun upgradeWaitsForReleaseAndHotelReplyOnBothRenderers() {
        fun capture(forced: Boolean) = ImageComposeScene(800, 820) { GalleryApp("slide-to-confirm") }.use { scene ->
            val name = if (forced) "slide-to-confirm-forced" else "slide-to-confirm"
            scene.frame(0)
            scene.frame(16)
            if (forced) scene.click("Force fallback")
            scene.frame(32)
            scene.frame(48)
            scene.frame(560, name)
            val bounds = scene.slide("Slide to upgrade").boundsInRoot
            val center = bounds.center
            val start = Offset(bounds.left + 28f, center.y)
            // Isolate the moving thumb from the backend badge and gallery switches.
            fun sample(ms: Long) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    buildList {
                        for (dy in -22 until 22) for (dx in -22 until 22) {
                            add(pixels.getColor(center.x.toInt() + dx, center.y.toInt() + dy))
                        }
                    }
                }
            }

            val idle = sample(561)
            scene.sendPointerEvent(PointerEventType.Press, start, timeMillis = 576, type = PointerType.Touch)
            scene.frame(576)
            scene.sendPointerEvent(PointerEventType.Move, center, timeMillis = 608, type = PointerType.Touch)
            for (ms in 608L..832L step 32) scene.frame(ms)
            scene.frame(848, "$name-mid")
            scene.node(if (forced) "Compose fallback · forced" else "Skia SkSL")
            val held = sample(849)
            assertNotEquals(idle, held)

            // Past the hotel's 75% threshold but short of the default 90%.
            val release = start + Offset((bounds.width - 56f) * 0.85f, 0f)
            scene.sendPointerEvent(PointerEventType.Move, release, timeMillis = 864, type = PointerType.Touch)
            scene.frame(864)
            scene.slide("Slide to upgrade")
            scene.sendPointerEvent(PointerEventType.Release, release, timeMillis = 880, type = PointerType.Touch)
            for (ms in 880L..1520L step 32) scene.frame(ms)
            scene.frame(1536, "$name-pending")
            assertEquals(bounds, scene.slide("Requesting upgrade").boundsInRoot)
            scene.click("Approve")
            for (ms in 1552L..2512L step 32) scene.frame(ms)
            scene.frame(2528, "$name-settled")
            assertEquals(bounds, scene.slide("Room upgraded").boundsInRoot)
            scene.slide("Slide to check in")
            held
        }

        assertNotEquals(capture(forced = false), capture(forced = true))
    }

    @Test
    fun compactRetryRequiresResetAndPreservesCheckInWithReducedMotion() {
        ImageComposeScene(360, 1200, Density(1f, 1.3f)) { GalleryApp("slide-to-confirm") }.use { scene ->
            fun confirm(label: String) {
                assertTrue(scene.slide(label).config[SemanticsActions.OnClick].action!!.invoke())
            }
            scene.frame(0)
            scene.frame(16)
            scene.click("Reduce motion")
            scene.frame(32)
            scene.frame(48)
            scene.frame(544, "slide-to-confirm-compact")
            val checkIn = scene.slide("Slide to check in").boundsInRoot
            val upgrade = scene.slide("Slide to upgrade").boundsInRoot
            assertTrue(checkIn.height >= 56f && upgrade.height >= 56f && checkIn.bottom < upgrade.top)
            assertTrue(upgrade.left >= 40f && upgrade.right <= 320f)
            confirm("Slide to check in")
            scene.frame(560)
            scene.slide("Checked in")
            confirm("Slide to upgrade")
            scene.frame(576)
            scene.click("Decline")
            scene.frame(592)
            scene.frame(608, "slide-to-confirm-failed")
            assertTrue(SemanticsProperties.Disabled in scene.slide("Upgrade declined").config)
            scene.click("Try again")
            scene.frame(624)
            scene.slide("Checked in")
            confirm("Slide to upgrade")
            scene.frame(640)
            scene.click("Approve")
            scene.frame(656)
            scene.slide("Room upgraded")
            scene.click("Reset")
            scene.frame(672)
            assertEquals(checkIn, scene.slide("Slide to check in").boundsInRoot)
            assertEquals(upgrade, scene.slide("Slide to upgrade").boundsInRoot)
        }
    }
}
