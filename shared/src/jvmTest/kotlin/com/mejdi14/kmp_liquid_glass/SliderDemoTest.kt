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

class SliderDemoTest {
    private fun ImageComposeScene.slider(steps: Int) =
        semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).single {
            it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)?.steps == steps
        }

    @Test
    fun dragUpdatesOnlyTextSizeAndRefractsTheTrackWhileHeld() {
        fun capture(forced: Boolean) = ImageComposeScene(800, 820) { GalleryApp("slider") }.use { scene ->
            scene.frame(0)
            scene.frame(16)
            if (forced) scene.click("Force fallback")
            scene.frame(32)
            scene.frame(48, if (forced) null else "slider")
            val bounds = scene.slider(23).boundsInRoot
            val center = Offset(bounds.center.x, bounds.bottom - 24f)
            val start = Offset(bounds.left + bounds.width * 0.3f, center.y)
            val progress = SemanticsProperties.ProgressBarRangeInfo
            assertEquals(9.5f, scene.slider(23).config[progress].current)
            scene.sendPointerEvent(PointerEventType.Press, start, timeMillis = 64, type = PointerType.Touch)
            scene.frame(64)
            scene.sendPointerEvent(PointerEventType.Move, center, timeMillis = 96, type = PointerType.Touch)
            for (ms in 96L..192L step 16) scene.frame(ms)
            scene.frame(208, if (forced) null else "slider-mid")
            for (ms in 224L..800L step 32) scene.frame(ms)
            scene.frame(816, if (forced) "slider-forced" else "slider-held")
            scene.node(if (forced) "Compose fallback · forced" else "Skia SkSL")
            assertEquals(14f, scene.slider(23).config[progress].current)

            // Compare the thumb alone, excluding the badge, readout and gallery settings.
            fun thumb(ms: Long) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    buildList {
                        for (dy in -16 until 16) for (dx in -24 until 24) {
                            add(pixels.getColor(center.x.toInt() + dx, center.y.toInt() + dy))
                        }
                    }
                }
            }
            val held = thumb(817)
            scene.sendPointerEvent(PointerEventType.Release, center, timeMillis = 832, type = PointerType.Touch)
            for (ms in 832L..1824L step 32) scene.frame(ms)
            scene.frame(1840, if (forced) null else "slider-settled")
            assertNotEquals(held, thumb(1841))
            assertEquals(bounds, scene.slider(23).boundsInRoot)
            assertEquals(14f, scene.slider(23).config[progress].current)
            assertEquals(0.68f, scene.slider(0).config[progress].current)
            held
        }

        assertNotEquals(capture(forced = false), capture(forced = true))
    }

    @Test
    fun compactReadoutCrossesTenWithoutMovingEitherSlider() {
        ImageComposeScene(360, 1200, Density(1f, 1.3f)) { GalleryApp("slider") }.use { scene ->
            scene.frame(0)
            scene.frame(16, "slider-compact")
            val brightness = scene.slider(0).boundsInRoot
            val size = scene.slider(23)
            val bounds = size.boundsInRoot
            assertTrue(brightness.height >= 48f && bounds.height >= 48f && brightness.bottom < bounds.top)
            assertTrue(bounds.left >= 40f && bounds.right <= 320f)
            assertEquals("9.5 pt", size.config[SemanticsProperties.StateDescription])
            assertTrue(size.config[SemanticsActions.SetProgress].action!!.invoke(10f))
            scene.frame(32)
            scene.frame(48, "slider-compact-ten")
            assertEquals("10.0 pt", scene.slider(23).config[SemanticsProperties.StateDescription])
            assertEquals(brightness, scene.slider(0).boundsInRoot)
            assertEquals(bounds, scene.slider(23).boundsInRoot)
        }
    }
}
