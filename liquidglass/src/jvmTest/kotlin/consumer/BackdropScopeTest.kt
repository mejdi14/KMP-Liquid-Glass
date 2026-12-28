package consumer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.BackdropSource
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassHost
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSurface
import com.mejdi14.liquidglass.LocalBackdrop
import com.mejdi14.liquidglass.LocalGlassMaterial
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class BackdropScopeTest {
    @Test
    fun hostBypassesOnlyItsOwnRecordingAndRetainsBothSlots() {
        val policy = mutableStateOf(GlassPreferences())
        val clear = GlassMaterial(tint = Color.Transparent)
        var sourceStarts = 0
        var contentStarts = 0
        var active: BackdropSource? = null
        lateinit var outer: BackdropSource
        var backend: GlassBackend? = null
        ImageComposeScene(160, 80) {
            CompositionLocalProvider(LocalGlassMaterial provides clear, LocalGlassPreferences provides policy.value) {
                GlassBackdrop(Modifier.fillMaxSize(), source = {
                    Box(Modifier.fillMaxSize().background(Color.Blue))
                }) {
                    outer = checkNotNull(LocalBackdrop.current)
                    GlassHost(Modifier.size(80.dp), source = {
                        assertEquals(1, remember { ++sourceStarts })
                        assertNull(LocalBackdrop.current)
                        assertEquals(clear, LocalGlassMaterial.current)
                        Box(Modifier.fillMaxSize().background(Color.Green))
                    }) {
                        assertEquals(1, remember { ++contentStarts })
                        active = LocalBackdrop.current
                        Box(Modifier.size(64.dp).background(Color.Magenta))
                        // A per-lens override must never reach through a bypassed host.
                        GlassSurface(
                            Modifier.size(64.dp),
                            preferences = GlassPreferences(),
                            onBackendChanged = { backend = it },
                        ) {}
                    }
                    // The ordinary backdrop still supports that same override.
                    Box(Modifier.offset(80.dp).size(80.dp).background(Color.Magenta)) {
                        GlassSurface(Modifier.fillMaxSize(), preferences = GlassPreferences()) {}
                    }
                }
            }
        }.use { scene ->
            fun frame(ms: Int, expected: Color, renderer: GlassBackend) {
                scene.render(ms * 1_000_000L).use { image ->
                    Bitmap.makeFromImage(image).use {
                        assertEquals(expected.toArgb(), it.getColor(32, 32))
                        assertEquals(Color.Green.toArgb(), it.getColor(76, 40))
                        assertEquals(Color.Blue.toArgb(), it.getColor(120, 40))
                    }
                }
                assertEquals(renderer, backend)
            }
            frame(0, Color.Green, GlassBackend.SkSL)
            val first = checkNotNull(active)
            assertNotSame(outer, first)
            policy.value = GlassPreferences(reducedMotion = true)
            frame(16, Color.Green, GlassBackend.SkSL)
            assertSame(first, active)
            policy.value = GlassPreferences(forceFallback = true)
            frame(32, Color.Magenta, GlassBackend.Compose)
            assertTrue(first.layer.isReleased)
            assertNull(active)
            policy.value = GlassPreferences(reducedTransparency = true)
            frame(48, Color.Magenta, GlassBackend.Compose)
            assertNull(active)
            policy.value = GlassPreferences()
            frame(64, Color.Green, GlassBackend.SkSL)
            assertNotSame(first, checkNotNull(active))
        }
        assertTrue(checkNotNull(active).layer.isReleased)
    }

    @Test
    fun replacingHostInvalidatesOldSourceEvenWithIdenticalBounds() {
        val id = mutableIntStateOf(0)
        val matrix = Matrix()
        lateinit var active: BackdropSource
        lateinit var lens: LayoutCoordinates
        ImageComposeScene(120, 80) {
            key(id.intValue) {
                GlassBackdrop(Modifier.size(100.dp, 80.dp), source = { assertNull(LocalBackdrop.current) }) {
                    active = checkNotNull(LocalBackdrop.current)
                    Box(Modifier.offset(8.dp, 12.dp).size(20.dp).onPlaced { lens = it })
                }
            }
        }.use { scene ->
            scene.render(0L).close()
            val old = active
            assertEquals(Offset(8f, 12f), old.mapping(lens, matrix, 3)?.sourceAt(Offset.Zero))
            id.intValue++
            scene.render(16_000_000L).close()
            assertNotSame(old, active)
            assertTrue(old.layer.isReleased)
            assertNull(old.mapping(lens, matrix, 3))
            assertEquals(Offset(8f, 12f), active.mapping(lens, matrix, 3)?.sourceAt(Offset.Zero))
        }
        assertTrue(active.layer.isReleased)
        assertNull(active.mapping(lens, matrix, 3))
    }

    @Test
    fun nestedHostsIsolateTheirSourceAndForeignRootsFallBack() {
        val clear = GlassMaterial(tint = Color.Transparent)
        lateinit var outer: BackdropSource
        ImageComposeScene(160, 80) {
            GlassBackdrop(Modifier.fillMaxSize(), source = {
                Box(Modifier.fillMaxSize().background(Color.Blue))
            }) {
                outer = checkNotNull(LocalBackdrop.current)
                Box(Modifier.fillMaxSize().background(Color.Magenta))
                GlassSurface(Modifier.size(64.dp), clear) {}
                GlassBackdrop(Modifier.offset(80.dp).size(80.dp), source = {
                    assertNull(LocalBackdrop.current)
                    Box(Modifier.fillMaxSize().background(Color.Green))
                }) {
                    Box(Modifier.fillMaxSize().background(Color.Magenta))
                    GlassSurface(Modifier.size(64.dp), clear) {}
                }
            }
        }.use { host ->
            host.render(0).use { image ->
                Bitmap.makeFromImage(image).use {
                    assertEquals(Color.Blue.toArgb(), it.getColor(32, 32))
                    assertEquals(Color.Green.toArgb(), it.getColor(112, 32))
                    assertEquals(Color.Magenta.toArgb(), it.getColor(72, 32))
                }
            }
            // Emulate a popup inheriting the composition local but owning a different root.
            ImageComposeScene(80, 80) {
                CompositionLocalProvider(LocalBackdrop provides outer) {
                    Box(Modifier.fillMaxSize().background(Color.Magenta))
                    GlassSurface(Modifier.size(64.dp), clear) {}
                }
            }.use { popup ->
                popup.render(0).use { image ->
                    Bitmap.makeFromImage(image).use {
                        assertEquals(Color.Magenta.toArgb(), it.getColor(32, 32))
                    }
                }
            }
        }
    }
}
