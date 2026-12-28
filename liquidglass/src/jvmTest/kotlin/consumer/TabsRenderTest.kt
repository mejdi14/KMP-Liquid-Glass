package consumer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassTab
import com.mejdi14.liquidglass.GlassTabs
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TabsRenderTest {
    private val options = listOf(GlassTab(32, "Day"), GlassTab(64, "Month"), GlassTab(40, "Year"))
    private var selected by mutableStateOf<Int?>(32)
    private var preferences by mutableStateOf(GlassPreferences())
    private var backend: GlassBackend? = null

    private fun scene() = ImageComposeScene(256, 64) {
        CompositionLocalProvider(LocalGlassPreferences provides preferences) {
            Column {
                GlassTabs(options, selected, { error("Unexpected proposal") }, onBackendChanged = { backend = it }) {
                    Spacer(Modifier.size(it.key.dp, 12.dp).background(Color.Black))
                }
            }
        }
    }

    private fun ImageComposeScene.line(ms: Int) = render(ms * 1_000_000L).use { image ->
        Bitmap.makeFromImage(image).use { bitmap -> List(256) { bitmap.getColor(it, 28) } }
    }

    @Test
    fun onlyPixelsInsideTheHeldLensAreMagnifiedAndReplayCanRestart() {
        scene().use { scene ->
            val start = scene.line(0)
            scene.line(16)
            assertEquals(32, start.take(68).count { it == Color.Black.toArgb() })
            assertEquals(Color.White.toArgb(), start[12])
            fun press(ms: Int) {
                scene.sendPointerEvent(
                    PointerEventType.Press, Offset(36f, 28f), timeMillis = ms.toLong(), type = PointerType.Touch,
                )
                scene.line(ms)
                val held = scene.line(ms + 16)
                assertEquals(GlassBackend.SkSL, backend)
                assertTrue(held.take(68).count { it == Color.Black.toArgb() } > 32)
                assertEquals(start.drop(72), held.drop(72))
            }
            press(32)
            scene.sendPointerEvent(PointerEventType.Release, Offset(36f, 28f), timeMillis = 64, type = PointerType.Touch)
            val focused = scene.line(64)
            assertEquals(Color(0xFF153CA4).toArgb(), focused[4])
            assertEquals(start.subList(8, 64), focused.subList(8, 64))
            assertEquals(GlassBackend.Compose, backend)
            press(96)
            preferences = GlassPreferences(forceFallback = true)
            assertEquals(focused, scene.line(128))
            assertEquals(GlassBackend.Compose, backend)
            preferences = GlassPreferences(reducedTransparency = true)
            assertEquals(focused, scene.line(144))
        }
    }

    @Test
    fun interruptedTravelContinuesFromCurrentPixelsAndReducedMotionSnaps() {
        scene().use { scene ->
            scene.line(0)
            val start = scene.line(16)
            selected = 40
            for (ms in 32..80 step 16) scene.line(ms)
            val moving = scene.line(96)
            assertTrue(moving != start)
            assertEquals(GlassBackend.SkSL, backend)
            selected = 64
            assertEquals(moving, scene.line(96))
            for (ms in 112..1104 step 16) scene.line(ms)
            val month = scene.line(1120)
            assertEquals(Color.White.toArgb(), month[76])
            assertEquals(Color.White.toArgb(), month[156])
            assertEquals(GlassBackend.Compose, backend)
            assertFalse(scene.hasInvalidations())
            selected = 40
            for (ms in 1136..1200 step 16) scene.line(ms)
            assertEquals(GlassBackend.SkSL, backend)
            preferences = GlassPreferences(reducedMotion = true)
            assertEquals(Color.White.toArgb(), scene.line(1216)[172])
            selected = 32
            assertEquals(start, scene.line(1232))
            selected = null
            assertTrue(Color.White.toArgb() !in scene.line(1248))
            assertEquals(GlassBackend.Compose, backend)
        }
    }

    @Test
    fun widthAndFontChangesRevealTheSelectedLocalizedLabelInBothDirections() {
        val label = "Prévisions de la semaine"
        val tabs = listOf(GlassTab(1, "Jour"), GlassTab(2, label), GlassTab(3, "Mois"))
        var scale by mutableStateOf(1f)
        var width by mutableStateOf(440.dp)
        var direction by mutableStateOf(LayoutDirection.Ltr)
        ImageComposeScene(460, 300) {
            CompositionLocalProvider(
                LocalDensity provides Density(1f, scale),
                LocalLayoutDirection provides direction,
            ) {
                Column { GlassTabs(tabs, 2, {}, Modifier.width(width)) }
            }
        }.use { scene ->
            fun bounds() = scene.semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
                .single { it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == label }.boundsInRoot
            scene.line(0)
            scene.line(16)
            val initial = bounds()
            width = 186.dp
            scale = 1.6f
            for (dir in listOf(LayoutDirection.Ltr, LayoutDirection.Rtl)) {
                direction = dir
                val start = if (dir == LayoutDirection.Ltr) 32 else 1300
                for (ms in start..start + 1100 step 32) scene.line(ms)
                val box = bounds()
                assertTrue(box.height > initial.height && box.width >= 176f, box.toString())
                scene.render((start + 1200) * 1_000_000L).use { image ->
                    Bitmap.makeFromImage(image).use { bitmap ->
                        assertEquals(Color.White.toArgb(), bitmap.getColor(box.center.x.toInt(), box.top.toInt() + 4))
                    }
                }
                assertFalse(scene.hasInvalidations())
            }
        }
    }
}
