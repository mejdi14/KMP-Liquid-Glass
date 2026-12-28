package consumer

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassButton
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ButtonRenderTest {
    private val source = MutableInteractionSource()
    private var backend: GlassBackend? = null
    private var preferences by mutableStateOf(GlassPreferences())
    private var enabled by mutableStateOf(true)
    private val ink = Color(0xFF152239)

    private fun scene() = ImageComposeScene(160, 80) {
        GlassBackdrop(Modifier.fillMaxSize(), source = {
            Box(Modifier.fillMaxSize().background(Color.Black))
        }) {
            CompositionLocalProvider(LocalGlassPreferences provides preferences) {
                GlassButton(
                    onClick = {},
                    modifier = Modifier.offset(16.dp, 16.dp).size(128.dp, 48.dp),
                    enabled = enabled,
                    interactionSource = source,
                    onBackendChanged = { backend = it },
                ) {
                    Box(Modifier.size(2.dp, 12.dp).background(ink))
                }
            }
        }
    }

    private fun ImageComposeScene.row(ms: Int) = render(ms * 1_000_000L).use { image ->
        Bitmap.makeFromImage(image).use { pixels -> List(160) { x -> pixels.getColor(x, 40) } }
    }

    @Test
    fun pressureSwellsTowardEachPressWithoutMovingForegroundAndSettlesAfterCancellation() {
        scene().use { scene ->
            val start = scene.row(0)
            assertEquals(GlassBackend.SkSL, backend)
            val left = PressInteraction.Press(Offset(12f, 24f))
            val right = PressInteraction.Press(Offset(116f, 24f))
            assertTrue(source.tryEmit(left))
            for (ms in 16..176 step 16) scene.row(ms)
            val held = scene.row(192)
            assertEquals(start[10], held[10])
            assertTrue(Color(held[14]).red > 0.5f, "Left side expands beyond resting edge")
            assertEquals(start[146], held[146])
            assertTrue(Color(held[28]).red > Color(held[132]).red + 0.05f)
            assertTrue(source.tryEmit(PressInteraction.Release(left)))
            for (ms in 208..240 step 16) scene.row(ms)
            val returning = scene.row(256)
            assertTrue(Color(returning[28]).red > Color(start[28]).red)
            assertTrue(Color(returning[28]).red < Color(held[28]).red)
            assertTrue(source.tryEmit(right))
            for (ms in 272..432 step 16) scene.row(ms)
            val repressed = scene.row(448)
            assertEquals(start[14], repressed[14])
            assertTrue(Color(repressed[146]).red > 0.5f)
            assertTrue(Color(repressed[132]).red > Color(repressed[28]).red + 0.05f)
            for (pixels in listOf(start, held, returning, repressed)) {
                assertEquals(listOf(79, 80), pixels.indices.filter { pixels[it] == ink.toArgb() })
            }
            assertTrue(source.tryEmit(PressInteraction.Cancel(right)))
            for (ms in 464..1200 step 16) scene.row(ms)
            assertEquals(start, scene.row(1216))
            assertFalse(scene.hasInvalidations())
        }
    }

    @Test
    fun reducedMotionInterruptsTheSpringAndFallbackRetainsContrastAndKeyboardOutline() {
        scene().use { scene ->
            val start = scene.row(0)
            val press = PressInteraction.Press(Offset(12f, 24f))
            assertTrue(source.tryEmit(press))
            for (ms in 16..144 step 16) scene.row(ms)
            preferences = GlassPreferences(reducedMotion = true, forceFallback = true)
            val still = scene.row(160)
            assertEquals(GlassBackend.Compose, backend)
            assertEquals(start[14], still[14])
            assertTrue(Color(still[28]).red > Color(start[28]).red)
            assertEquals(still, scene.row(176))
            assertFalse(scene.hasInvalidations())
            assertTrue(source.tryEmit(PressInteraction.Release(press)))
            scene.row(192)
            fun checkContrast(pixels: List<Int>) {
                val ratio = (Color(pixels[60]).luminance() + 0.05f) / (Color(pixels[80]).luminance() + 0.05f)
                assertTrue(ratio >= 4.5f, "Measured contrast $ratio")
            }
            checkContrast(scene.row(208))
            val button = scene.semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
                .single { SemanticsActions.OnClick in it.config }
            assertTrue(button.config[SemanticsActions.RequestFocus].action!!.invoke())
            scene.row(224)
            val focused = scene.row(240)
            assertTrue(Color(focused[11]).luminance() > 0.85f, "White keyline")
            val ring = Color(focused[13])
            assertTrue(ring.blue > ring.red + 0.4f && ring.luminance() < 0.15f, "Dark blue ring")
            enabled = false
            val disabled = scene.row(256)
            assertEquals(start[13], disabled[13])
            checkContrast(disabled)
        }
    }
}
