package consumer

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassButton
import com.mejdi14.liquidglass.GlassOverlayHost
import com.mejdi14.liquidglass.GlassPopover
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PopoverRenderTest {
    private var expanded by mutableStateOf(false)
    private var preferences by mutableStateOf(GlassPreferences())
    private var backend: GlassBackend? = null
    private val ink = Color(0xFF152239)
    private val scroll = ScrollState(0)

    private fun scene() = ImageComposeScene(480, 440) {
        GlassOverlayHost(Modifier.padding(12.dp)) {
            GlassBackdrop(Modifier.fillMaxSize(), source = {
                Box(Modifier.fillMaxSize().background(Color.Black))
            }) {
                // A lens replaying the source sees black, never this intervening magenta cover.
                Column(Modifier.fillMaxSize().background(Color.Magenta).verticalScroll(scroll)) {
                    Spacer(Modifier.height(160.dp))
                    CompositionLocalProvider(LocalGlassPreferences provides preferences) {
                        GlassPopover(
                            expanded, { expanded = false },
                            trigger = {
                                GlassButton({ expanded = true }, Modifier.testTag("trigger").size(88.dp, 48.dp)) {}
                            },
                            modifier = Modifier.padding(start = 40.dp),
                            onBackendChanged = { backend = it },
                        ) {
                            Box(Modifier.testTag("form").size(200.dp, 120.dp), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(2.dp, 12.dp).background(ink))
                            }
                        }
                    }
                    Spacer(Modifier.height(400.dp))
                }
            }
        }
    }

    private fun ImageComposeScene.bounds(tag: String): Rect =
        semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = false).single {
            it.config.getOrNull(SemanticsProperties.TestTag) == tag
        }.boundsInRoot

    private fun ImageComposeScene.frame(ms: Int) = render(ms * 1_000_000L).close()

    @Test
    fun measuredPanelFollowsScrollAndReversalThenFlipsAndClampsOnResize() {
        scene().use { scene ->
            scene.frame(0)
            expanded = true
            for (ms in 16..112 step 16) scene.frame(ms)
            val opening = scene.bounds("form")
            assertTrue(opening.width in 90f..198f, "Opening $opening")
            expanded = false
            for (ms in 128..176 step 16) scene.frame(ms)
            val closing = scene.bounds("form")
            assertTrue(closing.width < opening.width, "Reversed $closing from $opening")
            assertEquals(32f, scroll.dispatchRawDelta(32f))
            expanded = true
            for (ms in 192..288 step 16) {
                scene.frame(ms)
                val form = scene.bounds("form")
                val anchor = scene.bounds("trigger")
                val fraction = (form.width - anchor.width) / (200f - anchor.width)
                assertEquals(anchor.left, form.left, 1f)
                assertEquals(anchor.top + fraction * (anchor.height + 8f), form.top, 1f, "At $ms ms")
            }
            for (ms in 304..1008 step 32) scene.frame(ms)
            assertFalse(scene.hasInvalidations())
            assertEquals(Rect(52f, 196f, 252f, 316f), scene.bounds("form"))
            // The host origin, edge padding, keyboard-sized viewport and scrolling all participate.
            scene.constraints = Constraints.fixed(232, 276)
            repeat(3) { scene.frame(1024 + it * 16) }
            assertEquals(Rect(20f, 20f, 212f, 140f), scene.bounds("form"))
            scene.constraints = Constraints.fixed(480, 440)
            repeat(3) { scene.frame(1072 + it * 16) }
            assertEquals(Rect(52f, 196f, 252f, 316f), scene.bounds("form"))
        }
    }

    @Test
    fun reducedMotionInterruptsAndBothComposeOverridesKeepTheForegroundSharp() {
        scene().use { scene ->
            scene.frame(0)
            expanded = true
            for (ms in 16..96 step 16) scene.frame(ms)
            assertTrue(scene.bounds("form").width < 200f)
            fun sample(ms: Int): Color {
                scene.frame(ms)
                assertEquals(Rect(52f, 228f, 252f, 348f), scene.bounds("form"))
                return scene.render((ms + 16) * 1_000_000L).use { image ->
                    Bitmap.makeFromImage(image).use { bitmap ->
                        assertEquals(Color.Magenta.toArgb(), bitmap.getColor(38, 288))
                        assertEquals(ink.toArgb(), bitmap.getColor(152, 288))
                        val tint = Color(bitmap.getColor(120, 288))
                        assertTrue((tint.luminance() + 0.05f) / (ink.luminance() + 0.05f) > 4.5f)
                        tint
                    }
                }
            }
            preferences = GlassPreferences(reducedMotion = true)
            val replay = sample(112)
            assertEquals(GlassBackend.SkSL, backend)
            assertEquals(replay.red, replay.green, 0.01f)
            preferences = preferences.copy(forceFallback = true)
            assertTrue(sample(160).red > replay.red + 0.1f)
            assertEquals(GlassBackend.Compose, backend)
            preferences = GlassPreferences(reducedMotion = true, reducedTransparency = true)
            assertEquals(Color.White.toArgb(), sample(208).toArgb())
            assertEquals(GlassBackend.Compose, backend)
            expanded = false
            repeat(3) { scene.frame(256 + it * 16) }
            assertFalse(scene.hasInvalidations())
        }
    }

    @Test
    fun noHostUsesAnOpaquePopupWithoutSamplingTheOtherRoot() {
        expanded = true
        ImageComposeScene(300, 240) {
            GlassBackdrop(Modifier.fillMaxSize(), source = { Box(Modifier.fillMaxSize().background(Color.Red)) }) {
                GlassPopover(
                    expanded, { expanded = false },
                    trigger = { GlassButton({}, Modifier.size(100.dp, 48.dp)) {} },
                    onBackendChanged = { backend = it },
                ) { Box(Modifier.size(140.dp, 96.dp)) }
            }
        }.use { scene ->
            repeat(5) { scene.frame(it * 16) }
            assertEquals(2, scene.semanticsOwners.size)
            assertEquals(GlassBackend.Compose, backend)
            scene.render(96_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    assertEquals(Color.White.toArgb(), pixels.getColor(64, 86))
                    assertEquals(Color.Red.toArgb(), pixels.getColor(220, 86))
                }
            }
        }
    }
}
