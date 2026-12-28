package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ButtonDemoTest {
    private fun ImageComposeScene.bookmark(description: String) =
        semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).single {
            it.config.getOrNull(SemanticsProperties.ContentDescription) == listOf(description) &&
                SemanticsActions.OnClick in it.config
        }

    @Test
    @OptIn(InternalComposeUiApi::class)
    fun coastalTripUsesOneActionPerPressAndOneLabelDuringMotion() {
        ImageComposeScene(800, 820) { GalleryApp("button") }.use { scene ->
            scene.frame(0)
            scene.frame(16, "button")
            scene.node("Skia SkSL")
            assertTrue(SemanticsProperties.Disabled in scene.node("Back").config)
            val bounds = scene.node("Next stop", action = true).boundsInRoot
            fun sample(ms: Long) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    val x = bounds.center.x.toInt()
                    val y = bounds.top.toInt() + 9
                    (x - 18..x + 18).map { pixels.getColor(it, y) }
                }
            }
            val idle = sample(17)
            scene.sendPointerEvent(PointerEventType.Press, bounds.center)
            for (ms in 32L..224L step 16) scene.frame(ms, if (ms == 96L) "button-mid" else null)
            scene.frame(240, "button-pressed")
            assertNotEquals(idle, sample(241))
            scene.node("Stop 1 of 3 · Coral Bay")
            scene.sendPointerEvent(PointerEventType.Release, bounds.center)
            for (ms in 256L..1280L step 16) scene.frame(ms)
            scene.frame(1300, "button-settled")
            scene.node("Stop 2 of 3 · Gull Point")
            assertFalse(SemanticsProperties.Disabled in scene.node("Back").config)
            assertFalse(scene.hasInvalidations())

            val next = scene.node("Next stop", action = true)
            assertTrue(next.config[SemanticsActions.RequestFocus].action!!.invoke())
            scene.frame(1320)
            scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp))
            scene.frame(1340)
            scene.frame(1356)
            scene.frame(1436, "button-label")
            scene.node("Stop 3 of 3 · Sunset Beach")
            assertEquals(bounds, scene.node("Start over", action = true).boundsInRoot)
            val labels = scene.semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = false)
                .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
                .map { it.text }.filter { it == "Next stop" || it == "Start over" }
            assertEquals(listOf("Start over"), labels)
            scene.click("Start over")
            scene.frame(1452)
            scene.click("Next stop")
            scene.frame(1468)
            scene.node("Stop 2 of 3 · Gull Point")

            scene.click("Force fallback")
            scene.frame(1500)
            scene.frame(1516)
            scene.frame(2500, "button-forced")
            scene.node("Compose fallback · forced")
            scene.click("Reduce motion")
            scene.frame(2520)
            scene.click("Next stop")
            scene.frame(2536)
            scene.node("Start over", action = true)
            scene.node("Stop 3 of 3 · Sunset Beach")
        }
    }

    @Test
    fun compactButtonsWrapAndSaveEachStopIndependently() {
        ImageComposeScene(360, 1200, Density(1f, 1.3f)) { GalleryApp("button") }.use { scene ->
            scene.frame(0)
            scene.frame(16, "button-compact")
            val save = scene.bookmark("Save Coral Bay").boundsInRoot
            val next = scene.node("Next stop", action = true).boundsInRoot
            assertTrue(save.width >= 48f && save.height >= 48f)
            assertTrue(save.bottom < next.top && next.left > 0f && next.right < 360f)
            scene.sendPointerEvent(PointerEventType.Press, save.center)
            scene.sendPointerEvent(PointerEventType.Release, save.center)
            scene.frame(32)
            scene.bookmark("Remove Coral Bay from saved stops")
            scene.click("Next stop")
            scene.frame(48)
            scene.bookmark("Save Gull Point")
            scene.click("Back")
            scene.frame(64)
            scene.bookmark("Remove Coral Bay from saved stops")
        }
    }
}
