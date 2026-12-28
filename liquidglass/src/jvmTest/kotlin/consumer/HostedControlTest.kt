package consumer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassActionLabels
import com.mejdi14.liquidglass.GlassActionState
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSlideToConfirm
import com.mejdi14.liquidglass.GlassSlider
import com.mejdi14.liquidglass.GlassSwitch
import com.mejdi14.liquidglass.GlassTab
import com.mejdi14.liquidglass.GlassTabBar
import com.mejdi14.liquidglass.GlassTabs
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HostedControlTest {
    @Test
    fun stationaryLensesSampleTheSceneBehindAnOpaqueSiblingAndRespectOverrides() {
        var sky by mutableStateOf(Color.Red)
        var policy by mutableStateOf(GlassPreferences(reducedMotion = true))
        val action = GlassActionState()
        val tabs = listOf(GlassTab(1, "Bay"), GlassTab(2, "Pier"))
        val backends = arrayOfNulls<GlassBackend>(5)
        var recordings = 0
        ImageComposeScene(320, 320) {
            GlassBackdrop(Modifier.fillMaxSize(), source = {
                Canvas(Modifier.fillMaxSize()) {
                    recordings++
                    drawRect(sky)
                }
            }) {
                CompositionLocalProvider(LocalGlassPreferences provides policy) {
                    Column(Modifier.fillMaxSize().background(Color.White)) {
                        GlassSlideToConfirm(
                            action, GlassActionLabels("Send", "Sending", "Sent", "Failed"),
                            onConfirm = {}, onBackendChanged = { backends[0] = it },
                        )
                        GlassSlider(0.5f, {}, Modifier.height(48.dp), onBackendChanged = { backends[1] = it })
                        GlassSwitch(false, {}, onBackendChanged = { backends[2] = it })
                        GlassTabs(tabs, 1, {}, onBackendChanged = { backends[3] = it })
                        GlassTabBar(tabs, 1, {}, onBackendChanged = { backends[4] = it }) { _, _ -> }
                    }
                }
            }
        }.use { scene ->
            var clock = 0L
            fun pixels(expected: GlassBackend): IntArray {
                repeat(3) {
                    scene.render(clock).close()
                    clock += 16_000_000L
                }
                assertEquals(List(5) { expected }, backends.toList())
                return scene.render(clock).use { image ->
                    Bitmap.makeFromImage(image).use { bitmap ->
                        IntArray(320 * 320) { bitmap.getColor(it % 320, it / 320) }
                    }
                }
            }
            val warm = pixels(GlassBackend.SkSL)
            sky = Color.Blue
            val cool = pixels(GlassBackend.SkSL)
            assertEquals(2, recordings)
            assertFalse(scene.hasInvalidations())
            // The sibling hides the sky. A color change has to come through the actual lens.
            for (rows in listOf(0..55, 56..103, 104..151, 152..207, 208..260)) {
                val changed = (rows.first * 320 until (rows.last + 1) * 320).count { i ->
                    Color(cool[i]).blue - Color(warm[i]).blue > 0.1f
                }
                assertTrue(changed > 40, "Only $changed samples of the sky in rows $rows")
            }
            for (override in listOf(GlassPreferences(forceFallback = true), GlassPreferences(reducedTransparency = true))) {
                policy = override
                val flat = pixels(GlassBackend.Compose)
                sky = if (sky == Color.Red) Color.Blue else Color.Red
                assertTrue(flat.contentEquals(pixels(GlassBackend.Compose)))
            }
            policy = GlassPreferences()
            pixels(GlassBackend.SkSL)
        }
    }
}
