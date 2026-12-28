package consumer

import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassCheckbox
import com.mejdi14.liquidglass.GlassCheckboxShape
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CheckboxRenderTest {
    private var checked by mutableStateOf(false)
    private var preferences by mutableStateOf(GlassPreferences())
    private var backend: GlassBackend? = null

    private fun scene(shape: GlassCheckboxShape) = ImageComposeScene(96, 96, Density(2f)) {
        CompositionLocalProvider(LocalGlassPreferences provides preferences) {
            GlassCheckbox(
                checked, {}, Modifier.background(Color.White),
                shape = shape, onBackendChanged = { backend = it },
            )
        }
    }

    private fun ImageComposeScene.pixels(ms: Int) = render(ms * 1_000_000L).use { image ->
        Bitmap.makeFromImage(image).use { bitmap ->
            IntArray(96 * 96) { bitmap.getColor(it % 96, it / 96) }
        }
    }

    private fun IntArray.at(x: Int, y: Int) = Color(this[96 * y + x])

    // Exclude the rim. Only the white check can reach this intensity inside the blue field.
    private fun IntArray.mark() = indices.count {
        it % 96 in 32..63 && it / 96 in 36..59 && Color(this[it]).red > 0.99f
    }

    @Test
    fun reversingAtTheSameInstantPreservesThePartialStrokeAndLeavesNoDot() {
        scene(GlassCheckboxShape.RoundedSquare).use { scene ->
            val empty = scene.pixels(0)
            checked = true
            for (ms in 16..112 step 16) scene.pixels(ms)
            val midway = scene.pixels(128)
            checked = false
            assertTrue(midway.contentEquals(scene.pixels(128)))
            for (ms in 144..752 step 16) scene.pixels(ms)
            assertTrue(empty.contentEquals(scene.pixels(768)))
            assertFalse(scene.hasInvalidations())

            checked = true
            for (ms in 784..848 step 16) scene.pixels(ms)
            preferences = GlassPreferences(reducedMotion = true)
            val full = scene.pixels(864)
            assertTrue(midway.mark() in 1 until full.mark(), "Partial stroke must stop before the tip")
            assertTrue(full.contentEquals(scene.pixels(880)))
            checked = false
            assertTrue(empty.contentEquals(scene.pixels(896)))
            assertFalse(scene.hasInvalidations())
        }
    }

    @Test
    fun skslBendsTheInnerBorderAndFallbackPreservesTheMarkAndFocus() {
        scene(GlassCheckboxShape.Circle).use { scene ->
            val lens = scene.pixels(0)
            assertEquals(GlassBackend.SkSL, backend)
            preferences = GlassPreferences(reducedMotion = true, forceFallback = true)
            val plain = scene.pixels(16)
            assertEquals(GlassBackend.Compose, backend)
            // Beyond the one dp highlight, the shader pulls the dark border inward.
            assertTrue(plain.at(28, 48).red - lens.at(28, 48).red > 0.3f)
            assertEquals(plain.at(48, 48), lens.at(48, 48))
            assertEquals(Color.White, lens.at(8, 48))

            checked = true
            val forced = scene.pixels(32)
            val ratio = (forced.at(45, 56).luminance() + 0.05f) / (forced.at(48, 40).luminance() + 0.05f)
            assertTrue(ratio >= 4.5f, "Check contrast $ratio")
            preferences = GlassPreferences(reducedMotion = true, reducedTransparency = true)
            assertTrue(forced.contentEquals(scene.pixels(48)))
            assertEquals(GlassBackend.Compose, backend)
            val box = scene.semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
                .single { SemanticsActions.OnClick in it.config }
            assertTrue(box.config[SemanticsActions.RequestFocus].action!!.invoke())
            val focused = scene.pixels(64)
            assertTrue(focused.at(18, 48).red < 0.25f && forced.at(18, 48).red > 0.95f)
            assertEquals(forced.mark(), focused.mark())
        }
    }
}
