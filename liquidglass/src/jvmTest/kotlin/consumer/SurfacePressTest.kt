package consumer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassHost
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassPress
import com.mejdi14.liquidglass.GlassSurface
import com.mejdi14.liquidglass.actionLens
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals

class SurfacePressTest {
    @Test
    fun actionLensStopsReadingPressureAcrossLiveAndFallbackPolicyChanges() {
        var policy by mutableStateOf(GlassPreferences())
        var reads = 0
        val backends = mutableListOf<GlassBackend>()
        ImageComposeScene(160, 48) {
            GlassHost(preferences = policy, source = {
                Box(Modifier.fillMaxSize().background(Color.Blue))
            }) {
                Box(
                    Modifier.fillMaxSize().actionLens(
                        material = GlassMaterial.Clear,
                        progress = { 0f },
                        press = {
                            check(!policy.reducedMotion)
                            reads++
                            GlassPress()
                        },
                        onBackendChanged = { backends.add(it) },
                    ),
                )
            }
        }.use { scene ->
            fun frame(ms: Int, backend: GlassBackend) {
                reads = 0
                scene.render(ms * 1_000_000L).close()
                assertEquals(!policy.reducedMotion, reads > 0)
                assertEquals(backend, backends.last())
            }
            frame(0, GlassBackend.SkSL)
            policy = GlassPreferences(reducedMotion = true)
            frame(16, GlassBackend.SkSL)
            policy = GlassPreferences(reducedMotion = true, forceFallback = true)
            frame(32, GlassBackend.Compose)
            policy = GlassPreferences(reducedTransparency = true)
            frame(48, GlassBackend.Compose)
            policy = GlassPreferences()
            frame(64, GlassBackend.SkSL)
        }
    }

    @Test
    fun nestedLensesNeverRecordTheirForegroundAndOnlyReadPressureAtDraw() {
        var pressure by mutableStateOf<GlassPress?>(null)
        var background by mutableStateOf(Color.Blue)
        var draws = 0
        var compositions = 0
        val paths = mutableListOf<GlassBackend>()
        val clear = GlassMaterial.Clear.copy(tint = Color.Transparent)
        ImageComposeScene(200, 80) {
            GlassBackdrop(Modifier.fillMaxSize(), source = {
                Canvas(Modifier.fillMaxSize()) {
                    draws++
                    drawRect(background)
                }
                GlassSurface(Modifier.size(4.dp), onBackendChanged = { paths.add(it) }) {}
            }) {
                GlassSurface(Modifier.fillMaxSize(), clear.copy(tint = Color.Black)) {
                    GlassSurface(
                        Modifier.offset(10.dp, 10.dp).size(180.dp, 60.dp),
                        material = clear,
                        press = { pressure },
                        onBackendChanged = { paths.add(it) },
                    ) {
                        SideEffect { compositions++ }
                        Box(Modifier.offset(20.dp, 10.dp).size(1.dp, 40.dp).background(Color.Red))
                    }
                }
            }
        }.use { scene ->
            fun frame(ms: Int) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use {
                    assertEquals(Color.Black.toArgb(), it.getColor(6, 40))
                    assertEquals(Color.Red.toArgb(), it.getColor(30, 40))
                    listOf(it.getColor(31, 40), it.getColor(170, 40))
                }
            }
            val idle = frame(0)
            assertEquals(listOf(Color.Blue.toArgb(), Color.Blue.toArgb()), idle)
            pressure = GlassPress(Offset(20f, 30f), 0.5f)
            val left = frame(16)
            assertNotEquals(idle.first(), left.first())
            assertEquals(idle.last(), left.last())
            pressure = GlassPress(Offset(160f, 30f))
            val right = frame(32)
            assertEquals(idle.first(), right.first())
            assertNotEquals(idle.last(), right.last())
            pressure = null
            assertEquals(idle, frame(48))
            assertEquals(idle, frame(64))
            assertEquals(listOf(GlassBackend.Compose, GlassBackend.SkSL), paths)
            assertEquals(1, draws)
            background = Color.Cyan
            assertEquals(List(2) { Color.Cyan.toArgb() }, frame(80))
            assertEquals(2, draws)
            assertEquals(1, compositions)
            assertFalse(scene.hasInvalidations())
        }
    }

    @Test
    fun fallbackLightsOnPressAndReducedMotionInterruptsWithoutReadingTheProvider() {
        var moving by mutableStateOf(true)
        var pressed by mutableStateOf(false)
        ImageComposeScene(80, 80) {
            GlassSurface(
                Modifier.fillMaxSize().background(Color.Black),
                preferences = GlassPreferences(reducedMotion = !moving),
                press = {
                    check(moving)
                    if (pressed) GlassPress() else null
                },
            ) {}
        }.use { scene ->
            fun center(ms: Int) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { it.getColor(40, 40) }
            }
            val idle = center(0)
            pressed = true
            assertNotEquals(idle, center(16))
            moving = false
            assertEquals(idle, center(32))
            assertEquals(idle, center(48))
            assertFalse(scene.hasInvalidations())
        }
    }
}
