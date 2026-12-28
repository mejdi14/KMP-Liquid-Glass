package com.mejdi14.kmp_liquid_glass

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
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

class SweepDemoTest {
    private fun ImageComposeScene.start(ms: Long, label: String) {
        click(label)
        repeat(5) { frame(ms + 16L * (it + 1)) }
    }

    private fun ImageComposeScene.sky(ms: Long, y: Int): List<Int> = render(ms * 1_000_000L).use { image ->
        Bitmap.makeFromImage(image).use { bitmap ->
            (100..860).map { x -> bitmap.getColor(x, y) }
        }
    }

    @Test
    fun customWaveDividesTheTwoSkiesAndSettlesOnce() {
        ImageComposeScene(960, 760) { GalleryApp("sweep") }.use { scene ->
            scene.frame(0)
            scene.frame(16, "sweep")
            val y = scene.node("Moonrise").boundsInRoot.top.toInt() - 150
            val before = scene.sky(17, y)
            scene.start(32, "Custom sweep")
            scene.frame(192, "sweep-gather")
            scene.node("Scene changes · 0")
            scene.click("Quick sweep")
            scene.frame(320)
            scene.frame(480)
            scene.frame(512, "sweep-mid")
            val midway = scene.sky(513, y)
            scene.node("Daybreak")
            scene.node("Scene changes · 1")
            scene.frame(1100)
            scene.frame(1300)
            scene.frame(1700, "sweep-settled")
            val after = scene.sky(1701, y)
            assertNotEquals(before.first(), after.first())
            assertEquals(after.take(100), midway.take(100))
            assertEquals(before.takeLast(120), midway.takeLast(120))
            assertTrue(midway.indices.count { midway[it] != before[it] && midway[it] != after[it] } > 60)
            scene.node("Scene changes · 1")
            assertFalse(scene.hasInvalidations())
            scene.start(1720, "Quick sweep")
            scene.frame(2110)
            scene.frame(2200, "sweep-top")
            scene.frame(2800)
            scene.frame(3300)
            scene.node("Moonrise")
            scene.node("Scene changes · 2")
        }
    }

    @Test
    fun failedWorkAndInstantModesRemainUsableAtLargeText() {
        ImageComposeScene(360, 1400, density = Density(1f, 1.3f)) { GalleryApp("sweep") }.use { scene ->
            scene.frame(0)
            scene.frame(16)
            scene.start(32, "Simulate failure")
            scene.frame(600, "sweep-compact")
            scene.node("Couldn’t load the next scene.")
            scene.node("Moonrise")
            scene.node("Scene changes · 0")
            scene.click("Force fallback")
            scene.frame(632)
            scene.frame(664)
            scene.start(680, "Custom sweep")
            scene.node("Daybreak")
            scene.node("Scene changes · 1")
            scene.frame(1250, "sweep-forced")
            scene.click("Force fallback")
            scene.frame(1280)
            scene.click("Reduce motion")
            scene.frame(1312)
            scene.start(1344, "Quick sweep")
            scene.node("Moonrise")
            scene.node("Scene changes · 2")
            // Let the gallery's Material switch and press indications finish.
            repeat(12) { scene.frame(1500L + it * 100) }
            assertFalse(scene.hasInvalidations())
        }
    }

    @Test
    fun replacingTheDrawingSurfaceRestoresTheRouteWithoutReplayingTheRequest() {
        var saved: Map<String, List<Any?>>? = null
        // Model the gallery's web context-loss path. The old surface and its layers are disposed.
        for (i in 0..2) {
            val registry = SaveableStateRegistry(saved) { true }
            ImageComposeScene(960, 760) {
                CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                    GalleryApp("sweep")
                }
            }.use { scene ->
                scene.frame(0)
                scene.frame(16)
                if (i == 0) {
                    scene.click("Center")
                    scene.frame(32)
                }
                assertTrue(scene.node("Center").config[SemanticsProperties.Selected])
                if (i < 2) {
                    scene.start(48, "Custom sweep")
                    scene.frame(180)
                    if (i == 1) {
                        scene.frame(420)
                        scene.frame(480, "sweep-ring")
                    }
                } else {
                    scene.frame(4000)
                    assertFalse(scene.hasInvalidations())
                }
                scene.node(if (i == 0) "Moonrise" else "Daybreak")
                scene.node(if (i == 0) "Scene changes · 0" else "Scene changes · 1")
                saved = registry.performSave()
            }
        }
    }
}
