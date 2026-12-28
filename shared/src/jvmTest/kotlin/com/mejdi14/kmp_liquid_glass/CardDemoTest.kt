package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class CardDemoTest {
    @Test
    @OptIn(InternalComposeUiApi::class)
    fun tideRowsScrollUnderFixedCardAndRespondToRenderingPreferences() {
        ImageComposeScene(960, 820) { App() }.use { scene ->
            scene.frame(0)
            scene.click("Examples")
            scene.frame(16)
            scene.click("Glass card")
            for (ms in 32L..480L step 16) scene.frame(ms)
            scene.frame(500, "card")
            scene.node("Skia SkSL")
            val title = scene.node("Tide chart").boundsInRoot
            val button = scene.node("Next hour", action = true).boundsInRoot
            val first = scene.node("00h").boundsInRoot.top
            // Read a vertical strip inside the lens, clear of the letters and button.
            fun strip(ms: Long) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    (title.top.toInt()..button.bottom.toInt()).map { y ->
                        pixels.getColor(title.left.toInt() + 8, y)
                    }
                }
            }
            val idle = strip(510)
            scene.click("Next hour")
            for (ms in 530L..578L step 16) scene.frame(ms)
            scene.frame(594, "card-mid")
            val moving = strip(595)
            assertNotEquals(idle, moving)
            for (ms in 610L..1520L step 16) scene.frame(ms)
            scene.frame(1550, "card-settled")
            val settled = strip(1551)
            assertNotEquals(moving, settled)
            assertEquals(first, scene.node("01h").boundsInRoot.top)
            assertEquals(title, scene.node("Tide chart").boundsInRoot)
            assertEquals(button, scene.node("Next hour").boundsInRoot)
            assertFalse(scene.hasInvalidations())

            scene.click("Frosted")
            scene.frame(1600)
            scene.click("40 dp")
            scene.frame(1650)
            scene.frame(2200, "card-frost")
            assertTrue(scene.node("40 dp").config[SemanticsProperties.Selected])
            assertTrue(scene.node("Frosted").config[SemanticsProperties.Selected])
            assertNotEquals(settled, strip(2201))
            scene.click("Force fallback")
            scene.frame(2300)
            scene.frame(2900, "card-forced")
            scene.node("Compose fallback · forced")
            scene.click("Next hour")
            scene.frame(2950)
            scene.frame(2966)
            scene.click("Next hour")
            scene.frame(2982)
            scene.click("Reduce motion")
            scene.frame(3000)
            scene.frame(3016)
            assertEquals(first, scene.node("03h").boundsInRoot.top)
            val next = scene.node("Next hour", action = true)
            assertTrue(next.config[SemanticsActions.RequestFocus].action!!.invoke())
            scene.frame(3032)
            scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp))
            scene.frame(3048)
            scene.frame(3064)
            assertEquals(first, scene.node("04h").boundsInRoot.top)
            assertEquals(button, scene.node("Next hour").boundsInRoot)
        }
    }

    @Test
    fun compactCardsStackAtLargeFontScale() {
        ImageComposeScene(360, 1400, Density(1f, 1.3f)) { GalleryApp("card") }.use { scene ->
            scene.frame(0)
            scene.frame(16, "card-compact")
            val title = scene.node("Tide chart").boundsInRoot
            val button = scene.node("Next hour", action = true).boundsInRoot
            assertTrue(scene.node("19:42").boundsInRoot.bottom < title.top)
            assertTrue(title.bottom < button.top)
            assertTrue(button.height >= 48f && button.right < 360f)
        }
    }
}
