package consumer

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassActionLabels
import com.mejdi14.liquidglass.GlassActionState
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSlideToConfirm
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

class SlideToConfirmRenderTest {
    private var preferences by mutableStateOf(GlassPreferences())
    private var backend: GlassBackend? = null
    private val action = GlassActionState()

    private fun scene() = ImageComposeScene(320, 56) {
        CompositionLocalProvider(LocalGlassPreferences provides preferences) {
            GlassSlideToConfirm(
                action, GlassActionLabels("Slide to send", "Sending", "Sent", "Failed"),
                onConfirm = { fail("Unexpected confirmation") },
                fillColor = Color.Blue, onBackendChanged = { backend = it },
            )
        }
    }

    private fun ImageComposeScene.pixels(ms: Int) = render(ms * 1_000_000L).use { image ->
        Bitmap.makeFromImage(image).use { bitmap ->
            IntArray(320 * 56) { bitmap.getColor(it % 320, it / 320) }
        }
    }

    private fun IntArray.at(x: Int, y: Int) = Color(this[320 * y + x])

    private fun ImageComposeScene.pointer(event: PointerEventType, x: Int, ms: Int) {
        sendPointerEvent(event, Offset(x.toFloat(), 28f), timeMillis = ms.toLong(), type = PointerType.Touch)
    }

    @Test
    fun reducedMotionImmediatelyRevealsTheLabelAndPreservesItAcrossBackends() {
        preferences = GlassPreferences(reducedMotion = true)
        scene().use { scene ->
            val start = scene.pixels(0)
            scene.pointer(PointerEventType.Press, 28, 16)
            scene.pointer(PointerEventType.Move, 160, 32)
            val held = scene.pixels(32)
            assertEquals(GlassBackend.SkSL, backend)
            assertEquals(Color.Blue, held.at(80, 28))
            assertTrue(held.at(140, 28).red < 0.4f)
            assertTrue(held.at(180, 28).red > 0.7f)
            assertTrue(held.contentEquals(scene.pixels(320)))
            for (policy in listOf(preferences.copy(forceFallback = true), preferences.copy(reducedTransparency = true))) {
                preferences = policy
                val flat = scene.pixels(if (policy.forceFallback) 336 else 352)
                assertEquals(GlassBackend.Compose, backend)
                // Outside the lens the fill and newly positioned instruction stay identical.
                assertTrue(held.indices.all { it % 320 in 134..186 || held[it] == flat[it] })
                assertTrue((200..300).count { flat.at(it, 28).red < 0.4f } > 5)
                assertTrue(held.at(140, 28) != flat.at(140, 28))
                assertEquals(held.at(164, 28), flat.at(164, 28))
            }
            preferences = GlassPreferences(reducedMotion = true)
            scene.pointer(PointerEventType.Release, 160, 368)
            assertTrue(start.contentEquals(scene.pixels(368)))
        }
    }

    @Test
    fun earlyReleaseReturnsThroughIntermediatePositionsAndStops() {
        scene().use { scene ->
            val start = scene.pixels(0)
            scene.pointer(PointerEventType.Press, 28, 16)
            scene.pointer(PointerEventType.Move, 226, 32)
            for (ms in 32..320 step 16) scene.pixels(ms)
            scene.pointer(PointerEventType.Release, 226, 336)
            for (ms in 336..416 step 16) scene.pixels(ms)
            val spring = scene.pixels(432)
            assertEquals(Color.Blue, spring.at(56, 28))
            assertTrue(spring.at(196, 28) != Color.Blue)
            for (ms in 448..1536 step 16) scene.pixels(ms)
            assertTrue(start.contentEquals(scene.pixels(1552)))
            assertFalse(scene.hasInvalidations())
        }
    }
}
