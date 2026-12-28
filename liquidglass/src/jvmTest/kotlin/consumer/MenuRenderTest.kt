package consumer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassButton
import com.mejdi14.liquidglass.GlassMenu
import com.mejdi14.liquidglass.GlassMenuItem
import com.mejdi14.liquidglass.GlassOverlayHost
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSubmenu
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MenuRenderTest {
    private var preferences by mutableStateOf(GlassPreferences())
    private var expanded by mutableStateOf(true)
    private var time = 0L
    private val renderers = mutableListOf<GlassBackend>()
    private val longLabel = "إرسال نسخة من خط سير الرحلة إلى جميع المشاركين"

    private fun scene(rtl: Boolean = false) = ImageComposeScene(816, 440) {
        GlassOverlayHost(Modifier.padding(12.dp)) {
            GlassBackdrop(Modifier.fillMaxSize(), source = {
                Box(Modifier.fillMaxSize().background(Color.Black))
            }) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                    LocalGlassPreferences provides preferences,
                ) {
                    Box(Modifier.fillMaxSize().background(Color.Magenta), contentAlignment = Alignment.BottomEnd) {
                        GlassMenu(
                            expanded, { expanded = false },
                            listOf(GlassSubmenu("edit", "Edit", listOf(
                                GlassMenuItem("copy", "Copy") {},
                                GlassMenuItem("move", if (rtl) longLabel else "Move") {},
                                GlassMenuItem("cut", "Cut") {},
                                GlassMenuItem("paste", "Paste") {},
                            ))),
                            onBackendChanged = { renderers.add(it) },
                        ) {
                            GlassButton({ expanded = true }) { BasicText("More") }
                        }
                    }
                }
            }
        }
    }

    private fun ImageComposeScene.frames(count: Int) {
        repeat(count) { render(16_000_000L * ++time).close() }
    }

    private fun ImageComposeScene.node(label: String) =
        semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).single {
            it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == label
        }

    private fun ImageComposeScene.expand() {
        frames(5)
        assertTrue(node("Edit").config[SemanticsActions.Expand].action!!.invoke())
    }

    @Test
    fun flippedChildGrowsLeftFromItsRowAndReducedMotionFinishesImmediately() = scene().use { scene ->
        scene.expand()
        val parent = scene.node("Edit").boundsInRoot
        scene.frames(5)
        val early = scene.node("Copy").boundsInRoot
        assertTrue(early.width in 1f..200f, "$early")
        assertTrue(early.right in (parent.left - 19f)..parent.left, "$parent $early")
        preferences = preferences.copy(reducedMotion = true)
        scene.frames(3)
        val child = scene.node("Copy").boundsInRoot
        assertEquals(220f, child.width)
        assertEquals(parent.left - 18f, child.right)
        assertTrue(child.top >= 20f && child.top < parent.top)
        assertTrue(scene.node("Paste").boundsInRoot.bottom <= 420f)
        scene.frames(6)
        assertFalse(scene.hasInvalidations())
        assertTrue(scene.node("Edit").config[SemanticsActions.Collapse].action!!.invoke())
        scene.frames(4)
        assertTrue(scene.node("Edit").config[SemanticsProperties.Focused])
    }

    @Test
    fun liveResizeReflowsTheBranchAndKeepsWrappedTextAndKeyboardFocus() = scene(rtl = true).use { scene ->
        preferences = preferences.copy(reducedMotion = true)
        scene.expand()
        scene.frames(6)
        assertTrue(scene.node("Copy").boundsInRoot.left > scene.node("Edit").boundsInRoot.right)
        scene.constraints = Constraints.fixed(244, 440)
        scene.frames(8)
        val label = scene.node(longLabel).boundsInRoot
        assertTrue(label.left >= 20f && label.right <= 224f && label.height > 48f, "$label")
        assertTrue(scene.node("Copy").config[SemanticsProperties.Focused])
        scene.constraints = Constraints.fixed(816, 440)
        scene.frames(8)
        assertTrue(scene.node("Copy").boundsInRoot.left > scene.node("Edit").boundsInRoot.right)
        assertTrue(scene.node("Copy").config[SemanticsProperties.Focused])
    }

    @Test
    fun childSamplesOnlyTheBackdropWithLegibleInkOnAllThreePaths() = scene().use { scene ->
        preferences = GlassPreferences(reducedMotion = true)
        scene.expand()
        fun sample(): Color {
            scene.frames(6)
            val bounds = scene.node("Move").boundsInRoot
            val x = bounds.left.toInt()
            val y = bounds.center.y.toInt()
            return scene.render(16_000_000L * ++time).use { image ->
                Bitmap.makeFromImage(image).use { bitmap ->
                    assertEquals(Color.Magenta.toArgb(), bitmap.getColor(24, y))
                    val ink = Color(0xFF132441)
                    assertTrue((y - 10..y + 10).any { row ->
                        (x + 12..x + 64).any { bitmap.getColor(it, row) == ink.toArgb() }
                    })
                    val paper = Color(bitmap.getColor(x + 120, y))
                    assertTrue((paper.luminance() + 0.05f) / (ink.luminance() + 0.05f) >= 4.5f)
                    paper
                }
            }
        }
        val live = sample()
        assertTrue(renderers.count { it == GlassBackend.SkSL } >= 2, "$renderers")
        assertEquals(live.red, live.green, 0.01f)
        preferences = preferences.copy(forceFallback = true)
        val forced = sample()
        assertEquals(GlassBackend.Compose, renderers.last())
        assertTrue(forced.red > live.red + 0.1f && forced.green < forced.red)
        preferences = GlassPreferences(reducedMotion = true, reducedTransparency = true)
        assertEquals(Color.White.toArgb(), sample().toArgb())
        assertEquals(GlassBackend.Compose, renderers.last())
    }
}
