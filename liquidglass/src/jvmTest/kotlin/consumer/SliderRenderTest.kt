package consumer

import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSlider
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SliderRenderTest {
    private var preferences by mutableStateOf(GlassPreferences())
    private var value by mutableStateOf(0.5f)
    private var backend: GlassBackend? = null

    private fun scene() = ImageComposeScene(240, 48) {
        CompositionLocalProvider(LocalGlassPreferences provides preferences) {
            GlassSlider(
                value, { value = it }, Modifier.background(Color.White),
                activeColor = Color.Blue, onBackendChanged = { backend = it },
            )
        }
    }

    private fun ImageComposeScene.pixels(ms: Int) = render(ms * 1_000_000L).use { image ->
        Bitmap.makeFromImage(image).use { bitmap ->
            IntArray(240 * 48) { bitmap.getColor(it % 240, it / 240) }
        }
    }

    private fun IntArray.at(x: Int, y: Int) = Color(this[240 * y + x])

    private fun ImageComposeScene.pointer(event: PointerEventType, x: Int, ms: Int) {
        sendPointerEvent(event, Offset(x.toFloat(), 24f), timeMillis = ms.toLong(), type = PointerType.Touch)
    }

    @Test
    fun reducedMotionImmediatelyShowsBothTrackColorsAndOpaqueFallbackKeepsTheCenterMark() {
        preferences = GlassPreferences(reducedMotion = true)
        scene().use { scene ->
            val initial = scene.pixels(0)
            scene.pointer(PointerEventType.Press, 120, 16)
            val held = scene.pixels(16)
            assertEquals(GlassBackend.SkSL, backend)
            assertTrue(held.at(110, 24).red < 0.25f)
            assertTrue(held.at(130, 24).red in 0.5f..0.85f)
            assertEquals(initial.at(32, 24), held.at(32, 24))
            assertEquals(initial.at(208, 24), held.at(208, 24))
            assertTrue(held.contentEquals(scene.pixels(400)))

            preferences = preferences.copy(reducedTransparency = true)
            val solid = scene.pixels(416)
            assertEquals(GlassBackend.Compose, backend)
            assertEquals(Color.White, solid.at(110, 24))
            assertEquals(Color.White, solid.at(130, 24))
            assertEquals(Color.Blue, solid.at(120, 24))
            scene.pointer(PointerEventType.Release, 120, 432)
            assertTrue(initial.contentEquals(scene.pixels(432)))
        }
    }

    @Test
    fun fastDragStretchesBeyondTheHeldRimThenSettlesAtTheSameValue() {
        scene().use { scene ->
            scene.pixels(0)
            scene.pointer(PointerEventType.Press, 120, 16)
            for (ms in 16..656 step 16) scene.pixels(ms)
            scene.pointer(PointerEventType.Move, 70, 672)
            scene.pixels(672)
            scene.pointer(PointerEventType.Move, 120, 688)
            scene.pixels(688)
            val moving = scene.pixels(704)
            assertEquals(0.5f, value)
            for (ms in 720..1680 step 16) scene.pixels(ms)
            val held = scene.pixels(1696)
            // At 36 px from center the resting held lens ends and the stretched lens still covers the rail.
            assertEquals(Color.Blue, held.at(84, 24))
            assertTrue(moving.at(84, 24) != held.at(84, 24))
            assertEquals(0.5f, value)
            scene.pointer(PointerEventType.Release, 120, 1712)
            for (ms in 1712..2656 step 16) scene.pixels(ms)
            assertEquals(GlassBackend.Compose, backend)
            assertFalse(scene.hasInvalidations())
        }
    }
}
