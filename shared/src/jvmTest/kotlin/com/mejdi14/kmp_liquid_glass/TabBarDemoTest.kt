package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TabBarDemoTest {
    private fun ImageComposeScene.assertTab(label: String, selected: Boolean) {
        val config = node(label).config
        assertEquals(Role.Tab, config[SemanticsProperties.Role])
        assertEquals(selected, config[SemanticsProperties.Selected])
    }

    @Test
    fun heldLensPreviewsUntilReleaseWithAndWithoutSkSL() {
        fun heldPixels(forced: Boolean) = ImageComposeScene(800, 820) { GalleryApp("tab-bar") }.use { scene ->
            scene.frame(0)
            scene.frame(16)
            if (forced) scene.click("Force fallback")
            scene.frame(32)
            scene.frame(48, if (forced) null else "tab-bar")
            val sun = scene.node("Sun").boundsInRoot
            scene.sendPointerEvent(PointerEventType.Press, sun.center)
            for (ms in 64L..192L step 16) scene.frame(ms)
            scene.frame(208, if (forced) null else "tab-bar-mid")
            for (ms in 224L..800L step 32) scene.frame(ms)
            scene.frame(816, if (forced) "tab-bar-forced" else "tab-bar-held")
            scene.assertTab("Tides", true)
            scene.assertTab("Sun", false)
            scene.node(if (forced) "Compose fallback · forced" else "Skia SkSL")
            // Compare just the held cell, excluding the changing backend badge and settings.
            val held = scene.render(817_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    buildList {
                        for (y in sun.top.toInt() until sun.bottom.toInt()) {
                            for (x in sun.left.toInt() until sun.right.toInt()) add(pixels.getColor(x, y))
                        }
                    }
                }
            }
            scene.sendPointerEvent(PointerEventType.Release, sun.center)
            for (ms in 832L..1824L step 32) scene.frame(ms)
            scene.frame(1840, if (forced) null else "tab-bar-settled")
            scene.assertTab("Tides", false)
            scene.assertTab("Sun", true)
            scene.assertTab("Home", true)
            assertEquals(sun, scene.node("Sun").boundsInRoot)
            held
        }

        assertNotEquals(heldPixels(forced = false), heldPixels(forced = true))
    }

    @Test
    fun compactBarsKeepSeparateRoutesAndSupportExternalNavigation() {
        ImageComposeScene(360, 1200, Density(1f, 1.3f)) { GalleryApp("tab-bar") }.use { scene ->
            scene.frame(0)
            scene.frame(16, "tab-bar-compact")
            val home = scene.node("Home").boundsInRoot
            val notes = scene.node("Notes").boundsInRoot
            assertTrue(home.left >= 40f && notes.right <= 320f && home.bottom < notes.top)
            assertTrue(home.width >= 48f && home.height >= 48f && notes.width >= 48f && notes.height >= 48f)
            assertTrue(SemanticsProperties.Disabled in scene.node("Notes").config)
            scene.click("Saved")
            scene.frame(32)
            scene.click("Open map")
            scene.frame(48)
            scene.assertTab("Saved", true)
            scene.assertTab("Map", true)
            scene.assertTab("Tides", false)
            scene.sendPointerEvent(PointerEventType.Press, notes.center)
            scene.sendPointerEvent(PointerEventType.Release, notes.center)
            scene.frame(64)
            scene.assertTab("Map", true)
            scene.assertTab("Notes", false)
        }
    }
}
