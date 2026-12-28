package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class CheckboxDemoTest {
    private val forecast = "Morning forecast"
    private val tide = "Low tide at the rock pools"
    private val ferry = "Last ferry home"

    private fun ImageComposeScene.assertReminders(morning: Boolean, lowTide: Boolean) {
        val nodes = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
        assertEquals(3, nodes.count { it.config.getOrNull(SemanticsProperties.Role) == Role.Checkbox })
        fun check(label: String, checked: Boolean, enabled: Boolean) {
            val config = node(label).config
            assertEquals(Role.Checkbox, config[SemanticsProperties.Role])
            assertEquals(ToggleableState(checked), config[SemanticsProperties.ToggleableState])
            assertEquals(!enabled, SemanticsProperties.Disabled in config)
        }
        check(forecast, morning, true)
        check(tide, lowTide, true)
        check(ferry, false, false)
        assertEquals(!morning && lowTide, SemanticsProperties.Disabled in node("Restore defaults").config)
    }

    @Test
    fun remindersCanReverseAndResetUnderForcedFallback() {
        ImageComposeScene(800, 820) { GalleryApp("checkbox") }.use { scene ->
            scene.frame(0)
            scene.frame(16, "checkbox")
            scene.node("Skia SkSL")
            scene.assertReminders(false, true)
            val bounds = scene.node(tide).boundsInRoot
            // Sample the leading control separately from its label and the rest of the gallery.
            fun cap(ms: Long) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    buildList {
                        for (y in bounds.top.toInt() until bounds.bottom.toInt()) {
                            for (x in bounds.left.toInt() until bounds.left.toInt() + 48) {
                                add(pixels.getColor(x, y))
                            }
                        }
                    }
                }
            }
            val checked = cap(17)
            scene.click(tide)
            scene.frame(32)
            scene.assertReminders(false, false)
            scene.frame(48)
            scene.frame(128, "checkbox-mid")
            assertNotEquals(checked, cap(129))
            scene.click(tide)
            scene.frame(144)
            scene.assertReminders(false, true)
            scene.click(forecast)
            scene.frame(160)
            scene.assertReminders(true, true)
            for (ms in 176L..1184L step 16) scene.frame(ms)
            scene.frame(1200, "checkbox-settled")
            assertEquals(bounds, scene.node(tide).boundsInRoot)
            assertEquals(checked, cap(1201))
            assertFalse(scene.hasInvalidations())

            scene.click("Force fallback")
            scene.frame(1216)
            scene.frame(1232)
            scene.node("Compose fallback · forced")
            scene.click(tide)
            scene.frame(1248)
            scene.assertReminders(true, false)
            scene.click("Restore defaults")
            scene.frame(1264)
            scene.assertReminders(false, true)
            scene.frame(1280)
            scene.frame(2290, "checkbox-forced")
            scene.node("Compose fallback · forced")
        }
    }

    @Test
    fun compactRemindersWrapWithoutOverlappingTargets() {
        ImageComposeScene(360, 1200, Density(1f, 1.3f)) { GalleryApp("checkbox") }.use { scene ->
            scene.frame(0)
            scene.frame(16, "checkbox-compact")
            val first = scene.node(forecast).boundsInRoot
            val middle = scene.node(tide).boundsInRoot
            val last = scene.node(ferry).boundsInRoot
            assertTrue(first.bottom < middle.top && middle.bottom < last.top)
            assertTrue(middle.height > first.height && middle.left >= 40f && middle.right <= 320f)
            assertTrue(first.height >= 48f && last.height >= 48f)
            scene.click(tide)
            scene.frame(32)
            scene.assertReminders(false, false)
        }
    }
}
