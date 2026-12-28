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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSwitch
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SwitchRenderTest {
    private var checked by mutableStateOf(false)
    private var preferences by mutableStateOf(GlassPreferences())
    private var backend: GlassBackend? = null
    private val proposals = mutableListOf<Boolean>()

    private fun scene() = ImageComposeScene(120, 96, Density(2f)) {
        CompositionLocalProvider(LocalGlassPreferences provides preferences) {
            GlassSwitch(
                checked, { proposals.add(it) }, Modifier.background(Color.White),
                checkedColor = Color.Blue, onBackendChanged = { backend = it },
            )
        }
    }

    private fun ImageComposeScene.pixels(ms: Int) = render(ms * 1_000_000L).use { image ->
        Bitmap.makeFromImage(image).use { bitmap ->
            IntArray(120 * 96) { bitmap.getColor(it % 120, it / 120) }
        }
    }

    private fun IntArray.at(x: Int, y: Int) = Color(this[120 * y + x])

    private fun ImageComposeScene.pointer(event: PointerEventType, x: Int, ms: Int) {
        sendPointerEvent(event, Offset(x.toFloat(), 48f), timeMillis = ms.toLong(), type = PointerType.Touch)
    }

    @Test
    fun lensBendsTheTrackEdgeAndFallbackKeepsASolidKnob() {
        scene().use { scene ->
            scene.pixels(0)
            assertEquals(GlassBackend.Compose, backend)
            scene.pointer(PointerEventType.Press, 34, 16)
            scene.pointer(PointerEventType.Move, 60, 96)
            scene.pixels(96)
            val lens = scene.pixels(112)
            assertEquals(GlassBackend.SkSL, backend)
            // At half travel the fill ends at x=74. Near the rim the same column samples gray.
            assertTrue(lens.at(73, 48).blue > 0.95f)
            assertTrue(lens.at(73, 76).blue < 0.75f)
            assertTrue(lens.at(69, 76).blue > 0.9f)
            assertEquals(Color.White, lens.at(4, 4))
            preferences = GlassPreferences(forceFallback = true)
            val forced = scene.pixels(128)
            assertEquals(GlassBackend.Compose, backend)
            assertEquals(lens.at(12, 48), forced.at(12, 48))
            assertEquals(lens.at(108, 48), forced.at(108, 48))
            assertEquals(Color.White, forced.at(60, 48))
            val contrast = 1.05f / (forced.at(108, 48).luminance() + 0.05f)
            assertTrue(contrast >= 4.5f, "Fallback contrast $contrast")
            preferences = GlassPreferences(reducedTransparency = true)
            assertTrue(forced.contentEquals(scene.pixels(144)))
            scene.pointer(PointerEventType.Release, 60, 160)
        }
    }

    @Test
    fun declinedDragRollsBackAndInterruptedSpringRespectsReducedMotion() {
        scene().use { scene ->
            val idle = scene.pixels(0)
            val node = scene.semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
                .single { SemanticsActions.OnClick in it.config }
            assertTrue(node.config[SemanticsActions.RequestFocus].action!!.invoke())
            val start = scene.pixels(8)
            assertTrue(start.at(60, 8).red < 0.25f && idle.at(60, 8) == Color.White)
            scene.pointer(PointerEventType.Press, 34, 16)
            scene.pointer(PointerEventType.Move, 86, 96)
            val end = scene.pixels(96)
            assertEquals(Color.White, end.at(86, 48))
            scene.pointer(PointerEventType.Release, 86, 192)
            assertEquals(listOf(true), proposals)
            for (ms in 192..848 step 16) scene.pixels(ms)
            assertTrue(start.contentEquals(scene.pixels(864)))
            assertFalse(scene.hasInvalidations())

            checked = true
            for (ms in 880..944 step 16) scene.pixels(ms)
            val partial = scene.pixels(960)
            assertEquals(GlassBackend.SkSL, backend)
            checked = false
            assertTrue(partial.contentEquals(scene.pixels(960)))
            preferences = GlassPreferences(reducedMotion = true)
            assertTrue(start.contentEquals(scene.pixels(976)))
            checked = true
            assertTrue(end.contentEquals(scene.pixels(992)))
            assertEquals(GlassBackend.Compose, backend)
            assertEquals(listOf(true), proposals)
        }
    }
}
