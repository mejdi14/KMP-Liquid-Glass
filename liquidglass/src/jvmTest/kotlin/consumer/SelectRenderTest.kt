package consumer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Press
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Release
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassOverlayHost
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSelect
import com.mejdi14.liquidglass.GlassSelectOption
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SelectRenderTest {
    private var preferences by mutableStateOf(GlassPreferences())
    private var backend: GlassBackend? = null
    private val rows = listOf("Bay", "Cove", "Pier").map { GlassSelectOption(it, it) }

    private fun scene(above: Boolean = false) = ImageComposeScene(380, 420) {
        GlassOverlayHost(Modifier.padding(12.dp)) {
            GlassBackdrop(Modifier.fillMaxSize(), source = {
                Box(Modifier.fillMaxSize().background(Color.Black))
            }) {
                CompositionLocalProvider(
                    LocalGlassPreferences provides preferences,
                    LocalLayoutDirection provides if (above) LayoutDirection.Rtl else LayoutDirection.Ltr,
                ) {
                    Box(
                        Modifier.fillMaxSize().background(Color.Magenta).padding(32.dp),
                        contentAlignment = if (above) Alignment.BottomStart else Alignment.TopStart,
                    ) {
                        GlassSelect(
                            rows, "Bay", { error("Unexpected activation") }, "Destination",
                            modifier = Modifier.width(248.dp), onBackendChanged = { backend = it },
                        )
                    }
                }
            }
        }
    }

    private fun ImageComposeScene.nodes() = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
    private fun ImageComposeScene.trigger() = nodes().single {
        it.config.getOrNull(SemanticsProperties.Role) == Role.DropdownList
    }.boundsInRoot
    private fun ImageComposeScene.panel() = nodes().single { SemanticsActions.Dismiss in it.config }.boundsInRoot

    private fun ImageComposeScene.tap(at: Offset) {
        sendPointerEvent(Press, at, type = PointerType.Mouse)
        sendPointerEvent(Release, at, type = PointerType.Mouse)
    }

    private fun ImageComposeScene.frame(ms: Int) = render(ms * 1_000_000L).close()

    @Test
    fun measuredNeckNarrowsAndSplitsOnBothSidesOfTheTrigger() {
        for (above in listOf(false, true)) scene(above).use { scene ->
            scene.frame(0)
            val anchor = scene.trigger()
            val edge = if (above) anchor.top else anchor.bottom
            scene.tap(anchor.center)
            val widths = mutableListOf<Int>()
            for (ms in 16..320 step 16) {
                scene.render(ms * 1_000_000L).use sample@{ image ->
                    if (ms < 64) return@sample
                    val panel = scene.panel()
                    val facing = if (above) panel.bottom else panel.top
                    val gap = if (above) edge - facing else facing - edge
                    if (gap < 10f) return@sample
                    assertEquals(anchor.center.x, panel.center.x, 1f)
                    Bitmap.makeFromImage(image).use { bitmap ->
                        val y = ((edge + facing) / 2f).toInt()
                        val connected = (0 until bitmap.width).filter { Color(bitmap.getColor(it, y)).green > 0.4f }
                        if (connected.isNotEmpty()) assertEquals(anchor.center.x, connected.average().toFloat(), 1f)
                        widths += connected.size
                    }
                }
            }
            val wide = widths.indexOfFirst { it > 40 }
            val narrow = widths.indexOfLast { it in 2..30 }
            assertTrue(wide in 0 until narrow, "No narrowing neck $widths")
            assertEquals(0, widths.last(), "Neck did not separate $widths")
            for (ms in 336..976 step 32) scene.frame(ms)
            val settled = scene.panel()
            assertEquals(anchor.width, settled.width, 0.1f)
            assertEquals(8f, if (above) edge - settled.bottom else settled.top - edge, 0.1f)
            assertFalse(scene.hasInvalidations())
        }
    }

    @Test
    fun reopensFromClosingBoundsThenReducedMotionImmediatelySettlesAndDismisses() {
        scene().use { scene ->
            scene.frame(0)
            val anchor = scene.trigger()
            scene.tap(anchor.center)
            for (ms in 16..480 step 16) scene.frame(ms)
            val height = scene.panel().height
            scene.tap(Offset(24f, 24f))
            for (ms in 496..560 step 16) scene.frame(ms)
            scene.tap(anchor.center)
            for (ms in 576..608 step 16) scene.frame(ms)
            assertTrue(scene.panel().height in 20f..(height - 1f))
            preferences = GlassPreferences(reducedMotion = true)
            repeat(3) { scene.frame(624 + 16 * it) }
            assertEquals(height, scene.panel().height, 0.1f)
            scene.tap(Offset(24f, 24f))
            repeat(4) { scene.frame(672 + 16 * it) }
            assertTrue(scene.nodes().none { SemanticsActions.Dismiss in it.config })
            assertFalse(scene.hasInvalidations())
        }
    }

    @Test
    fun renderedListSamplesOnlyTheBackdropAndKeepsInkLegibleOnBothOverrides() {
        preferences = GlassPreferences(reducedMotion = true)
        scene().use { scene ->
            scene.frame(0)
            scene.tap(scene.trigger().center)
            fun sample(ms: Int): Color {
                repeat(4) { scene.frame(ms + 16 * it) }
                val panel = scene.panel()
                val y = panel.center.y.toInt()
                return scene.render((ms + 64) * 1_000_000L).use { image ->
                    Bitmap.makeFromImage(image).use { bitmap ->
                        val ink = Color(0xFF132441)
                        assertEquals(Color.Magenta.toArgb(), bitmap.getColor(24, y))
                        val text = (y - 10..y + 10).flatMap { row ->
                            (panel.left.toInt() + 16..panel.left.toInt() + 60).map { bitmap.getColor(it, row) }
                        }
                        assertTrue(ink.toArgb() in text)
                        val sample = Color(bitmap.getColor(panel.center.x.toInt(), y))
                        assertTrue((sample.luminance() + 0.05f) / (ink.luminance() + 0.05f) >= 4.5f)
                        sample
                    }
                }
            }
            val live = sample(16)
            assertEquals(GlassBackend.SkSL, backend)
            assertEquals(live.red, live.green, 0.01f)
            preferences = preferences.copy(forceFallback = true)
            val forced = sample(96)
            assertEquals(GlassBackend.Compose, backend)
            assertTrue(forced.red > live.red + 0.1f && forced.green < forced.red)
            preferences = GlassPreferences(reducedTransparency = true, reducedMotion = true)
            assertEquals(Color.White.toArgb(), sample(176).toArgb())
            assertEquals(GlassBackend.Compose, backend)
        }
    }
}
