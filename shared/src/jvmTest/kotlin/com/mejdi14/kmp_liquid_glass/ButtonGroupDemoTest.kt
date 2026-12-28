package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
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

class ButtonGroupDemoTest {
    @Test
    fun addingAGuestWaitsForReleaseOnBothRenderers() {
        fun capture(forced: Boolean) = ImageComposeScene(800, 820) { GalleryApp("button-group") }.use { scene ->
            val name = if (forced) "button-group-forced" else "button-group"
            scene.frame(0)
            scene.frame(16)
            if (forced) scene.click("Force fallback")
            scene.frame(32)
            scene.frame(48)
            scene.frame(560, name)
            scene.node(if (forced) "Compose fallback · forced" else "Skia SkSL")
            assertTrue(SemanticsProperties.Disabled in scene.node("Reset").config)
            val add = scene.node("Add guest", action = true)
            assertEquals(Role.Button, add.config[SemanticsProperties.Role])
            val bounds = add.boundsInRoot

            // Sample only this action, away from the gallery badge, status line and settings.
            fun sample(ms: Long) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    buildList {
                        for (y in bounds.top.toInt() until bounds.bottom.toInt()) {
                            for (x in bounds.left.toInt() until bounds.right.toInt()) add(pixels.getColor(x, y))
                        }
                    }
                }
            }

            val idle = sample(561)
            scene.sendPointerEvent(PointerEventType.Press, bounds.center)
            for (ms in 576L..672L step 16) scene.frame(ms)
            scene.frame(688, "$name-mid")
            val midway = scene.node("Add guest").boundsInRoot
            assertEquals(bounds.height, midway.height)
            for (ms in 704L..1024L step 32) scene.frame(ms)
            scene.frame(1040, "$name-held")
            val held = scene.node("Add guest").boundsInRoot
            assertTrue(bounds.width < midway.width && midway.width < held.width)
            assertEquals(bounds.height, held.height)
            assertNotEquals(idle, sample(1041))
            scene.node("Sunset sail · 18:30 · 2 guests")
            scene.sendPointerEvent(PointerEventType.Release, bounds.center)
            scene.sendPointerEvent(PointerEventType.Move, Offset(8f, 8f))
            for (ms in 1056L..2080L step 32) scene.frame(ms)
            scene.frame(2096, "$name-settled")
            scene.node("Sunset sail · 18:30 · 3 guests")
            assertFalse(SemanticsProperties.Disabled in scene.node("Reset").config)
            assertFalse(scene.hasInvalidations())
            idle
        }

        assertNotEquals(capture(forced = false), capture(forced = true))
    }

    @Test
    fun compactToolbarsChangeTimeAndPartyIndependentlyAndResetTogether() {
        ImageComposeScene(360, 1200, Density(1f, 1.3f)) { GalleryApp("button-group") }.use { scene ->
            scene.frame(0)
            scene.frame(16)
            scene.click("Reduce motion")
            scene.frame(32)
            scene.frame(48)
            scene.frame(560, "button-group-compact")
            val add = scene.node("Add guest").boundsInRoot
            val remove = scene.node("Remove guest").boundsInRoot
            val earlier = scene.node("Earlier").boundsInRoot
            val later = scene.node("Later").boundsInRoot
            assertTrue(add.bottom <= remove.top && remove.bottom < earlier.top && earlier.right <= later.left)
            for (bounds in listOf(add, remove, earlier, later)) {
                assertTrue(bounds.left >= 40f && bounds.right <= 320f)
                assertTrue(bounds.width >= 48f && bounds.height >= 48f)
            }
            scene.click("Later")
            scene.frame(576)
            scene.node("Sunset sail · 19:00 · 2 guests")
            scene.click("Remove guest")
            scene.frame(592)
            scene.node("Sunset sail · 19:00 · 1 guest")
            assertTrue(SemanticsProperties.Disabled in scene.node("Remove guest").config)
            scene.click("Reset")
            scene.frame(608)
            scene.node("Sunset sail · 18:30 · 2 guests")
            scene.click("Earlier")
            scene.frame(624)
            scene.node("Sunset sail · 18:00 · 2 guests")
        }
    }
}
