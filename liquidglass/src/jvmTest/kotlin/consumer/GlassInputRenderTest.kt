package consumer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassInput
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GlassInputRenderTest {
    private val state = TextFieldState()
    private var preferences by mutableStateOf(GlassPreferences())
    private var event by mutableIntStateOf(0)
    private var message by mutableStateOf<String?>(null)
    private var backend: GlassBackend? = null
    private var time = 0L

    private fun scene(label: String = "Arrival", scale: Float = 1f) =
        ImageComposeScene(280, 300, Density(1f, scale)) {
            GlassBackdrop(Modifier.fillMaxSize(), source = {
                Box(Modifier.fillMaxSize().background(Color.Black))
            }) {
                CompositionLocalProvider(LocalGlassPreferences provides preferences) {
                    GlassInput(
                        state, label, Modifier.offset(20.dp, 12.dp).width(240.dp),
                        clearLabel = "Effacer", error = message, validationEvent = event,
                        onBackendChanged = { backend = it },
                    )
                }
            }
        }

    private fun ImageComposeScene.editor() = semanticsOwners.single()
        .getAllSemanticsNodes(mergingEnabled = true).single { SemanticsProperties.EditableText in it.config }

    private fun ImageComposeScene.advance(count: Int) = repeat(count) {
        time += 16
        render(time * 1_000_000L).close()
    }

    private fun <T> ImageComposeScene.pixels(block: (Bitmap) -> T) =
        render(time * 1_000_000L).use { image -> Bitmap.makeFromImage(image).use(block) }

    @Test
    fun shakeOccursOncePerEventAndStopsImmediatelyOnPolicyChange() {
        preferences = GlassPreferences(forceFallback = true)
        state.setTextAndPlaceCursorAtEnd("12")
        scene().use { scene ->
            scene.advance(3)
            val bounds = scene.editor().boundsInRoot
            fun edge(): Int {
                assertEquals(bounds, scene.editor().boundsInRoot)
                assertEquals(message, scene.editor().config[SemanticsProperties.Error])
                return scene.pixels { pixels ->
                    (10..30).first { Color(pixels.getColor(it, bounds.center.y.toInt())).red > 0.4f }
                }
            }
            message = "Date indisponible"
            repeat(2) { eventIndex ->
                val edges = List(20) {
                    scene.advance(1)
                    edge()
                }
                assertEquals(4, edges.max() - edges.min(), edges.toString())
                val rest = edges.last()
                message = "Choisissez une autre date"
                state.setTextAndPlaceCursorAtEnd("13$eventIndex")
                repeat(6) {
                    scene.advance(1)
                    assertEquals(rest, edge())
                }
                assertFalse(scene.hasInvalidations())
                event++
            }
            scene.advance(3)
            preferences = GlassPreferences(reducedMotion = true)
            scene.advance(2)
            val rest = edge()
            event++
            repeat(6) {
                scene.advance(1)
                assertEquals(rest, edge())
            }
            preferences = GlassPreferences()
            repeat(6) {
                scene.advance(1)
                assertEquals(rest, edge())
            }
            assertFalse(scene.hasInvalidations())
        }
    }

    @Test
    fun clearGapSplitsThenRejoinsAndRapidReversalCanSnapToOpaque() {
        scene().use { scene ->
            scene.advance(3)
            val full = scene.editor().boundsInRoot
            fun sample(x: Int) = scene.pixels { Color(it.getColor(x, full.center.y.toInt())).red }
            val gap = full.right.toInt() - 52
            assertEquals(GlassBackend.SkSL, backend)
            assertTrue(sample(gap) > 0.7f)
            state.setTextAndPlaceCursorAtEnd("12")
            scene.advance(32)
            assertTrue(sample(gap) < 0.1f)
            assertEquals(full.width - 56f, scene.editor().boundsInRoot.width)
            state.clearText()
            scene.advance(6)
            val halfway = scene.editor().boundsInRoot.width
            assertTrue(halfway > full.width - 56f && halfway < full.width)
            assertTrue(sample(gap) > 0.7f)
            state.setTextAndPlaceCursorAtEnd("15")
            scene.advance(2)
            preferences = GlassPreferences(reducedMotion = true, reducedTransparency = true)
            scene.advance(2)
            assertEquals(GlassBackend.Compose, backend)
            assertTrue(sample(gap) < 0.1f)
            state.clearText()
            scene.advance(1)
            assertEquals(full, scene.editor().boundsInRoot)
            assertTrue(sample(gap) > 0.99f)
            assertEquals(0f, sample(6))
            scene.advance(3)
            assertFalse(scene.hasInvalidations())
        }
    }

    @Test
    fun largeLocalizedLabelWrapsAndTextStaysLegibleWithFallbackAndFocus() {
        state.setTextAndPlaceCursorAtEnd("HHH")
        for (opaque in listOf(false, true)) {
            preferences = GlassPreferences(reducedTransparency = opaque, forceFallback = !opaque)
            scene("Heure d’arrivée prévue à destination", 1.5f).use { scene ->
                scene.advance(3)
                assertEquals(GlassBackend.Compose, backend)
                val editor = scene.editor()
                val bounds = editor.boundsInRoot
                assertTrue(bounds.top > 65f)
                scene.pixels { pixels ->
                    val paper = Color(pixels.getColor(140, bounds.center.y.toInt())).luminance()
                    val ink = (40..78).minOf { x ->
                        Color(pixels.getColor(x, bounds.center.y.toInt())).luminance()
                    }
                    assertTrue((paper + 0.05f) / (ink + 0.05f) > 4.5f)
                }
                assertTrue(editor.config[SemanticsActions.RequestFocus].action!!.invoke())
                scene.advance(3)
                assertEquals(bounds, scene.editor().boundsInRoot)
                scene.pixels { pixels ->
                    assertTrue((1..5).any { dy ->
                        val color = Color(pixels.getColor(115, bounds.top.toInt() - dy))
                        color.blue > color.red + 0.3f
                    })
                }
            }
        }
    }
}
