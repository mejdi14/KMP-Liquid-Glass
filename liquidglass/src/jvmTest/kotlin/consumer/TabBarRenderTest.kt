package consumer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Move
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Press
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Release
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalPlatformWindowInsets
import androidx.compose.ui.platform.PlatformInsets
import androidx.compose.ui.platform.PlatformWindowInsets
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassTab
import com.mejdi14.liquidglass.GlassTabBar
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class TabBarRenderTest {
    private val tabs = listOf("Map", "Nearby", "Saved", "Profile").map { GlassTab(it, it) }
    private var preferences by mutableStateOf(GlassPreferences())
    private var selected by mutableStateOf("Nearby")
    private var backend: GlassBackend? = null
    private var ms = 0L

    private fun scene() = ImageComposeScene(560, 180) {
        CompositionLocalProvider(LocalGlassPreferences provides preferences) {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                GlassTabBar(tabs, selected, { error("Unexpected navigation") }, onBackendChanged = { backend = it }) { _, ink ->
                    Spacer(Modifier.size(18.dp).background(ink))
                }
            }
        }
    }

    private fun ImageComposeScene.bounds(label: String) = semanticsOwners.single()
        .getAllSemanticsNodes(mergingEnabled = true)
        .single { it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == label }.boundsInRoot

    private fun ImageComposeScene.frame() {
        ms += 16
        render(ms * 1_000_000L).close()
    }

    private fun ImageComposeScene.line(y: Int) = render(ms * 1_000_000L).use { image ->
        Bitmap.makeFromImage(image).use { bitmap -> List(bitmap.width) { bitmap.getColor(it, y) } }
    }

    private fun ImageComposeScene.pointer(event: PointerEventType, at: Offset) {
        sendPointerEvent(event, at, timeMillis = ms + 16, type = PointerType.Touch)
        frame()
    }

    @Test
    fun onlyThePulledEndStretchesAndTheLensReturnsToTheOwner() {
        scene().use { scene ->
            scene.frame()
            scene.frame()
            val map = scene.bounds("Map")
            val profile = scene.bounds("Profile")
            val y = map.center.y.toInt()
            val idle = scene.line(y)
            for (side in listOf(-1, 1)) {
                val edge = if (side == -1) map.left else profile.right
                val outside = Offset(edge + side * 80, map.center.y)
                scene.pointer(Press, scene.bounds(selected).center)
                scene.pointer(Move, outside)
                repeat(8) { scene.frame() }
                assertEquals(GlassBackend.SkSL, backend)
                val pulled = scene.line(y)
                val probe = (edge + side * 20).toInt()
                assertEquals(Color.Black.toArgb(), idle[probe])
                assertTrue(pulled[probe] != idle[probe])
                assertEquals(idle[560 - probe], pulled[560 - probe])
                assertEquals(map, scene.bounds("Map"))
                assertEquals(profile, scene.bounds("Profile"))
                scene.pointer(Release, outside)
                repeat(70) { scene.frame() }
                assertEquals(idle, scene.line(y))
                assertEquals(GlassBackend.Compose, backend)
                assertFalse(scene.hasInvalidations())
            }
        }
    }

    @Test
    fun stillModeSnapsWithoutStretchAndOpaqueFallbackKeepsTheSelectedInk() {
        preferences = GlassPreferences(reducedMotion = true, reducedTransparency = true)
        scene().use { scene ->
            scene.frame()
            scene.frame()
            val target = scene.bounds("Saved")
            val y = target.top.toInt() + 16
            val idle = scene.line(y)
            scene.pointer(Press, target.center)
            val held = scene.line(y)
            assertEquals(GlassBackend.Compose, backend)
            assertEquals(Color(0xFF1345B8).toArgb(), held[target.center.x.toInt()])
            assertEquals(Color.White.toArgb(), held[target.center.x.toInt() - 20])
            val outside = Offset(540f, target.center.y)
            scene.pointer(Move, outside)
            assertEquals(idle, scene.line(y))
            scene.pointer(Release, outside)
            selected = "Saved"
            scene.frame()
            assertEquals(held, scene.line(y))
            scene.frame()
            assertFalse(scene.hasInvalidations())
        }
    }

    @Test
    fun resizingWithLargeLabelsKeepsTheBarAboveTheKeyboardAndInsideCutouts() {
        val insets = object : PlatformWindowInsets {
            override val displayCutout = PlatformInsets(left = 24, right = 12)
            override val systemBars = PlatformInsets(bottom = 20)
            override val ime = PlatformInsets(bottom = 60)
        }
        val label = "Enregistrés récemment"
        val options = tabs.dropLast(1) + GlassTab("last", label)
        ImageComposeScene(560, 240, Density(1f, 1.5f)) {
            CompositionLocalProvider(LocalPlatformWindowInsets provides insets) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    GlassTabBar(options, "last", { error("Resize must cancel input") }) { _, _ -> }
                }
            }
        }.use { scene ->
            scene.frame()
            val initial = scene.bounds(label)
            scene.pointer(Press, scene.bounds("Map").center)
            scene.constraints = Constraints.fixed(280, 220)
            scene.frame()
            val resized = scene.bounds(label)
            assertTrue(resized.width in 48f..(initial.width - 1f))
            assertEquals(24f + 6f, scene.bounds("Map").left)
            assertEquals(280f - 12f - 6f, resized.right)
            assertEquals(220f - 60f - 6f, resized.bottom)
            scene.pointer(Release, scene.bounds("Nearby").center)
            repeat(70) { scene.frame() }
            assertEquals(Color.White.toArgb(), scene.line(resized.top.toInt() + 6)[resized.center.x.toInt()])
            assertFalse(scene.hasInvalidations())
        }
    }
}
