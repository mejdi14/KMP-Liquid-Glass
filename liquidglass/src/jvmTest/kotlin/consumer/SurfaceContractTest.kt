package consumer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSurface
import com.mejdi14.liquidglass.LocalGlassMaterial
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class SurfaceContractTest {
    @Test
    fun scopedStylesCanBeOverriddenWithoutAddingActionsOrClippingContent() {
        // Disable optical displacement and lighting to probe exact clipping at the host boundary.
        val clear = GlassMaterial.Clear.copy(tint = Color.Transparent, refraction = 0.dp, highlight = 0f)
        val paths = mutableListOf<GlassBackend>()
        ImageComposeScene(240, 60) {
            GlassBackdrop(Modifier.fillMaxSize(), source = {
                Box(Modifier.fillMaxSize().background(Color.Blue))
            }) {
                Row(Modifier.background(Color.Magenta)) {
                    CompositionLocalProvider(
                        LocalGlassMaterial provides clear,
                        LocalGlassPreferences provides GlassPreferences(reducedTransparency = true),
                    ) {
                        GlassSurface { Box(Modifier.size(60.dp)) }
                        GlassSurface(
                            Modifier.size(60.dp),
                            preferences = GlassPreferences(),
                            cornerRadius = Dp.Infinity,
                            onBackendChanged = { paths.add(it) },
                        ) {
                            Box(Modifier.size(2.dp).background(Color.Red))
                        }
                        GlassSurface(
                            Modifier.size(60.dp),
                            preferences = GlassPreferences(),
                            sampleBackdrop = false,
                            onBackendChanged = { paths.add(it) },
                        ) {}
                    }
                    GlassSurface(Modifier.size(60.dp), material = clear, cornerRadius = 0.dp) {}
                }
            }
        }.use { scene ->
            scene.render(0).use { image ->
                Bitmap.makeFromImage(image).use {
                    assertEquals(Color.White.toArgb(), it.getColor(30, 30))
                    assertEquals(Color.Red.toArgb(), it.getColor(60, 0))
                    assertEquals(Color.Magenta.toArgb(), it.getColor(64, 4))
                    assertEquals(Color.Blue.toArgb(), it.getColor(90, 30))
                    assertEquals(Color.Magenta.toArgb(), it.getColor(150, 30))
                    assertEquals(Color.Blue.toArgb(), it.getColor(184, 4))
                }
            }
            assertEquals(listOf(GlassBackend.SkSL, GlassBackend.Compose), paths)
            for (node in scene.semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)) {
                assertFalse(SemanticsActions.OnClick in node.config)
            }
        }
    }
}
