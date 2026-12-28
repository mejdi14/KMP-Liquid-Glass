package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ActionButtonDemoTest {
    @Test
    fun inviteMergesOnBothRenderersAndWaitsForOneReplyAfterDoublePress() {
        fun capture(forced: Boolean) = ImageComposeScene(800, 820) { GalleryApp("action-button") }.use { scene ->
            val name = if (forced) "action-button-forced" else "action-button"
            scene.frame(0)
            scene.frame(16)
            if (forced) scene.click("Force fallback")
            scene.frame(32)
            scene.frame(48, name)
            scene.node(if (forced) "Compose fallback · forced" else "Skia SkSL")
            val bounds = scene.node("Send invite", action = true).boundsInRoot

            // Isolate the trailing shoulders, away from the changing label and center icon.
            fun rim(ms: Long) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    buildList {
                        for (x in bounds.right.toInt() - 64 until bounds.right.toInt()) {
                            for (dy in 2..10) {
                                add(pixels.getColor(x, bounds.top.toInt() + dy))
                                add(pixels.getColor(x, bounds.bottom.toInt() - dy))
                            }
                        }
                    }
                }
            }

            val idle = rim(49)
            repeat(2) {
                scene.sendPointerEvent(PointerEventType.Press, bounds.center)
                scene.sendPointerEvent(PointerEventType.Release, bounds.center)
            }
            for (ms in 64L..128L step 16) scene.frame(ms)
            scene.frame(144, "$name-mid")
            val mid = rim(145)
            assertNotEquals(idle, mid)
            for (ms in 160L..800L step 32) scene.frame(ms)
            scene.frame(1400, "$name-pending")
            val merged = rim(1401)
            assertNotEquals(mid, merged)
            assertNotEquals(idle, merged)
            scene.node("Attempt 1")
            assertEquals(bounds, scene.node("Sending").boundsInRoot)
            scene.click("Deliver")
            scene.frame(1416)
            scene.frame(1432, "$name-settled")
            assertEquals(merged, rim(1433))
            scene.node("Delivered in 1 attempt")
            assertEquals(bounds, scene.node("Invite sent").boundsInRoot)
            scene.node("Save trip", action = true)
            scene.click("Reset")
            scene.frame(1448)
            scene.frame(1464)
            assertEquals(idle, rim(2900))
            mid
        }

        assertNotEquals(capture(forced = false), capture(forced = true))
    }

    @Test
    fun savingCancelingAndRetryingHaveTheSameOutcomeWithReducedMotion() {
        for (still in listOf(false, true)) {
            ImageComposeScene(800, 820) { GalleryApp("action-button") }.use { scene ->
                scene.frame(0)
                scene.frame(16)
                if (still) scene.click("Reduce motion")
                scene.frame(32)
                scene.click("Save trip")
                scene.frame(48)
                scene.node("Trip saved")
                scene.click("Send invite")
                scene.frame(64)
                scene.click("Cancel")
                scene.frame(80)
                scene.node("Invite canceled")
                scene.node("Trip saved")
                scene.click("Send invite")
                scene.frame(96)
                scene.node("Attempt 2")
                scene.click("Fail")
                scene.frame(112)
                scene.node("Delivery failed. Try sending again.")
                scene.click("Retry invite")
                scene.frame(128)
                scene.node("Attempt 3")
                scene.click("Deliver")
                scene.frame(144)
                scene.node("Invite sent")
                scene.node("Delivered in 3 attempts")
                scene.click("Reset")
                scene.frame(160)
                scene.node("Save trip", action = true)
                scene.node("Send invite", action = true)
                assertTrue(SemanticsProperties.Disabled in scene.node("Reset").config)
            }
        }
    }

    @Test
    fun compactActionsWrapWithSeparateTargetsAtLargeType() {
        ImageComposeScene(360, 1200, Density(1f, 1.3f)) { GalleryApp("action-button") }.use { scene ->
            scene.frame(0)
            scene.frame(16, "action-button-compact")
            val save = scene.node("Save trip").boundsInRoot
            val send = scene.node("Send invite").boundsInRoot
            assertTrue(save.height >= 48f && send.height >= 48f && save.bottom < send.top)
            assertTrue(send.left >= 40f && send.right <= 320f)
            scene.click("Send invite")
            scene.frame(32)
            scene.frame(48)
            scene.frame(1400)
            scene.click("Fail")
            scene.frame(1416)
            scene.frame(1432)
            scene.frame(2900, "action-button-failed")
            assertEquals(send, scene.node("Retry invite", action = true).boundsInRoot)
        }
    }
}
