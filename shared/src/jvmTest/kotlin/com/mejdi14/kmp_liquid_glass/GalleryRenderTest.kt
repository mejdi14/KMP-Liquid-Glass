package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class GalleryRenderTest {
    @Test
    fun panAndOverridesKeepTheLensStationary() {
        ImageComposeScene(800, 680) { GalleryApp(Diagnostics) }.use { scene ->
            val idle = scene.capture(0, "idle")
            val title = scene.node("Clear", action = false).boundsInRoot
            scene.click("Pan grid")
            scene.render(16_000_000L).close()
            scene.render(32_000_000L).close()
            val midway = scene.capture(632, "midway")
            val settled = scene.capture(1400, "settled")
            assertNotEquals(midway, settled)
            assertEquals(title, scene.node("Clear", action = false).boundsInRoot)
            scene.click("Force fallback")
            scene.render(1_440_000_000L).close()
            assertEquals(settled, scene.capture(2000, "forced"))
            scene.node("Compose fallback · forced")
            scene.click("Reduce motion")
            scene.capture(2040)
            scene.click("Reset grid")
            val reset = scene.capture(2080)
            assertEquals(idle, reset)
            assertEquals(reset, scene.capture(3000))
            assertNotEquals(settled, reset)
            scene.click("Frosted")
            scene.capture(3040)
            assertTrue(scene.node("Frosted", action = true).config[SemanticsProperties.Selected])
            scene.click("2×")
            scene.render(3_080_000_000L).close()
            scene.capture(3700, "density")
            assertTrue(scene.node("2×").config[SemanticsProperties.Selected])
            assertEquals(ToggleableState.On, scene.node("2×").config[SemanticsProperties.ToggleableState])
            assertEquals(ToggleableState.Off, scene.node("1×").config[SemanticsProperties.ToggleableState])
            scene.click("Reduce transparency")
            scene.render(3_740_000_000L).close()
            scene.capture(4400, "opaque")
        }
    }

    @Test
    fun isolatedReplayRevealsOnlyTheGridUnderTheLens() {
        ImageComposeScene(800, 680) { GalleryApp(Diagnostics) }.use { scene ->
            // Compare a line of pixels through the rounded lens and across the adjacent grid.
            fun strip(time: Long, name: String) = scene.render(time * 1_000_000L).use { image ->
                val dir = File("build/reports/glass").apply { mkdirs() }
                checkNotNull(image.encodeToData()).use { File(dir, "$name.png").writeBytes(it.bytes) }
                Bitmap.makeFromImage(image).use { pixels -> (0 until 800).map { pixels.getColor(it, 177) } }
            }
            val live = strip(0, "live")
            scene.render(8_000_000L).close()
            scene.node("Skia SkSL")
            scene.click("Isolate replay")
            scene.render(16_000_000).close()
            val isolated = strip(600, "isolated")
            assertEquals(live.slice(300..500), isolated.slice(300..500))
            assertNotEquals(live.slice(60..180), isolated.slice(60..180))
            scene.click("Pan grid")
            scene.render(640_000_000).close()
            scene.render(660_000_000).close()
            val panned = strip(1300, "isolated-pan")
            assertEquals(isolated.slice(60..180), panned.slice(60..180))
            assertNotEquals(isolated.slice(300..500), panned.slice(300..500))
            scene.click("Force fallback")
            scene.render(1_400_000_000).close()
            val bypass = strip(2200, "bypass")
            assertEquals(1, bypass.slice(300..500).distinct().size)
            assertNotEquals(isolated.slice(300..500), bypass.slice(300..500))
        }
    }

    @Test
    @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
    fun focusedMaterialRespondsToKeyboard() {
        ImageComposeScene(800, 680) { GalleryApp(Diagnostics) }.use { scene ->
            scene.render(0L).close()
            val tinted = scene.node("Tinted")
            assertTrue(tinted.config[SemanticsActions.RequestFocus].action!!.invoke())
            scene.render(16_000_000L).close()
            scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp))
            scene.render(32_000_000L).close()
            assertTrue(scene.node("Tinted", action = true).config[SemanticsProperties.Selected])
        }
    }

    @Test
    fun compactSceneHasOneAccessibleSwitchPerSetting() {
        ImageComposeScene(360, 840, Density(1f, 1.15f)) { GalleryApp(Diagnostics) }.use { scene ->
            scene.capture(0, "compact")
            for (name in listOf("Isolate replay", "Reduce motion", "Reduce transparency", "Force fallback")) {
                assertTrue(scene.node(name).boundsInRoot.height >= 48)
            }
        }
    }

    // Sample a strip through the grid, outside the fixed lens and controls.
    private fun ImageComposeScene.capture(millis: Long, name: String? = null): List<Int> =
        render(millis * 1_000_000).use { image ->
            if (name != null) {
                val dir = File("build/reports/glass").apply { mkdirs() }
                checkNotNull(image.encodeToData()).use { File(dir, "$name.png").writeBytes(it.bytes) }
            }
            Bitmap.makeFromImage(image).use { pixels ->
                (60 until 180).map { pixels.getColor(it, 180) }
            }
        }
}
