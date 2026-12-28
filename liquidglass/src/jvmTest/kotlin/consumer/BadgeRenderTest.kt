package consumer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassBadge
import com.mejdi14.liquidglass.GlassBadgeSeparator
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class BadgeRenderTest {
    private var preferences by mutableStateOf(GlassPreferences())
    private var backend: GlassBackend? = null
    private var y by mutableStateOf(8)
    private var label by mutableStateOf("I")
    private var speed by mutableStateOf(1f)
    private var style by mutableStateOf(TextStyle(fontSize = 18.sp))
    private var direction by mutableStateOf(LayoutDirection.Ltr)

    private fun scene() = ImageComposeScene(144, 132) {
        CompositionLocalProvider(
            LocalGlassPreferences provides preferences,
            LocalLayoutDirection provides direction,
        ) {
            Box(Modifier.size(144.dp, 56.dp).background(Color.White).clipToBounds()) {
                GlassBadge(
                    label, Modifier.offset(16.dp, y.dp).size(112.dp, 40.dp),
                    separator = GlassBadgeSeparator.Space,
                    loopsPerSecond = speed, style = style, onBackendChanged = { backend = it },
                )
            }
        }
    }

    // Center 12 rows, ignoring the shadow. The repeat starts at the center of the lens.
    private fun ImageComposeScene.strip(ms: Int) = render(ms * 1_000_000L).use { image ->
        Bitmap.makeFromImage(image).use { bitmap ->
            List(112 * 12) { bitmap.getColor(16 + it % 112, 22 + it / 112) }
        }
    }

    @Test
    fun clippingPausesTheClockAndReentryDoesNotCatchUp() {
        scene().use { scene ->
            for (ms in 0..96 step 16) scene.strip(ms)
            val moving = scene.strip(120)
            y = 72 // In the window, outside the clipping parent.
            repeat(3) { scene.strip(120) }
            for (ms in 136..232 step 16) scene.strip(ms)
            assertFalse(scene.hasInvalidations())
            y = 8
            val returned = scene.strip(3712)
            assertEquals(moving, returned)
            for (ms in 3728..3792 step 16) scene.strip(ms)
            assertTrue(scene.hasInvalidations())
            assertNotEquals(returned, scene.strip(3992))
        }
    }

    @Test
    fun fallbackCentersOneHighContrastGlyphAndStopsSchedulingOnReducedMotion() {
        preferences = GlassPreferences(forceFallback = true)
        scene().use { scene ->
            for (ms in 0..96 step 16) scene.strip(ms)
            assertEquals(GlassBackend.Compose, backend)
            assertNotEquals(scene.strip(112), scene.strip(352))
            preferences = preferences.copy(reducedMotion = true)
            val still = scene.strip(368)
            assertEquals(still, scene.strip(960))
            assertFalse(scene.hasInvalidations())
            val ink = still.indices.filter {
                it % 112 in 8..103 && Color(still[it]).luminance() > 0.75f
            }.map { it % 112 }
            assertTrue(ink.isNotEmpty() && ink.all { it in 51..60 })
            val contrast = (still.slice(51..60).maxOf { Color(it).luminance() } + 0.05f) /
                (Color(still[30]).luminance() + 0.05f)
            assertTrue(contrast >= 4.5f, "Measured contrast $contrast")
            preferences = GlassPreferences(reducedTransparency = true)
            speed = 0f
            scene.strip(976)
            assertEquals(GlassBackend.Compose, backend)
            assertEquals(scene.strip(992), scene.strip(1600))
            assertFalse(scene.hasInvalidations())
        }
    }

    @Test
    fun hoverDoublesTheRateAndExitRestoresIt() {
        scene().use { scene ->
            for (ms in 0..96 step 16) scene.strip(ms)
            scene.sendPointerEvent(PointerEventType.Move, Offset(72f, 28f))
            scene.strip(112)
            val hovered = scene.strip(128)
            assertNotEquals(hovered, scene.strip(378))
            assertEquals(hovered, scene.strip(628))
            scene.sendPointerEvent(PointerEventType.Move, Offset(4f, 4f))
            scene.strip(644)
            val normal = scene.strip(660)
            assertNotEquals(normal, scene.strip(1160))
            assertEquals(normal, scene.strip(1660))
        }
    }

    @Test
    fun oneGlyphAndBidirectionalTextKeepTheirJoinAfterRemeasurement() {
        scene().use { scene ->
            fun checkPeriod(start: Int): List<Int> {
                repeat(5) { scene.strip(start) }
                val initial = scene.strip(start)
                for (offset in 0 until 1000 step 16) {
                    val frame = scene.strip(start + offset)
                    assertTrue(frame.indices.any { it % 112 in 8..103 && Color(frame[it]).green > 0.75f })
                    if (offset == 256) assertNotEquals(initial, frame)
                }
                val before = scene.strip(start + 999)
                val seam = scene.strip(start + 1000)
                val after = scene.strip(start + 1001)
                assertEquals(initial, seam)
                fun distance(other: List<Int>) = seam.indices.sumOf {
                    kotlin.math.abs(Color(seam[it]).green - Color(other[it]).green).toDouble()
                }
                assertTrue(distance(before) < 20 && distance(after) < 20, "Discontinuous loop at $start")
                return initial
            }
            checkPeriod(0)
            direction = LayoutDirection.Rtl
            label = "A אב"
            val bidi = checkPeriod(1100)
            style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 21.sp)
            assertNotEquals(bidi, checkPeriod(2200))
            label = "تم تغيير موعد مغادرة الرحلة B12 إلى صباح الغد"
            scene.strip(3400)
            assertEquals(scene.strip(3416), scene.strip(3900))
            assertFalse(scene.hasInvalidations())
        }
    }

    @Test
    fun skslDisplacesPassingStrokesOnlyInTheRim() {
        fun sampleCycle(forced: Boolean): List<List<Int>> {
            preferences = GlassPreferences(forceFallback = forced)
            return scene().use { scene ->
                repeat(5) { scene.strip(0) }
                assertEquals(if (forced) GlassBackend.Compose else GlassBackend.SkSL, backend)
                (0 until 1000 step 32).map { scene.strip(it) }
            }
        }
        val shader = sampleCycle(false)
        val plain = sampleCycle(true)
        fun difference(frame: Int, x: Int): Float {
            val i = 6 * 112 + x
            return kotlin.math.abs(Color(shader[frame][i]).green - Color(plain[frame][i]).green)
        }
        // Exclude the one-pixel highlight. A stroke passing the rim moves by several pixels.
        assertTrue(shader.indices.any { frame -> (2..5).any { difference(frame, it) > 0.45f } })
        assertTrue(shader.indices.all { frame -> (10..101).all { difference(frame, it) < 0.02f } })
    }
}
