package consumer

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassButtonAction
import com.mejdi14.liquidglass.GlassButtonGroup
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ButtonGroupRenderTest {
    private val reports = mutableListOf<GlassBackend>()
    private var preferences by mutableStateOf(GlassPreferences())
    private var time = 0L

    private fun scene(
        actions: List<GlassButtonAction<Int>>,
        orientation: Orientation = Orientation.Horizontal,
        scale: Float = 1f,
    ) = ImageComposeScene(280, 300, Density(1f, scale)) {
        GlassBackdrop(Modifier.fillMaxSize(), source = {
            Box(Modifier.fillMaxSize().background(Color.Black))
        }) {
            CompositionLocalProvider(LocalGlassPreferences provides preferences) {
                GlassButtonGroup(
                    actions, Modifier.offset(20.dp, 20.dp).widthIn(max = 240.dp), orientation,
                    onBackendChanged = { reports.add(it) },
                )
            }
        }
    }

    private fun ImageComposeScene.buttons() = semanticsOwners.single()
        .getAllSemanticsNodes(mergingEnabled = true)
        .filter { it.config.getOrNull(SemanticsProperties.Role) == Role.Button }

    private fun ImageComposeScene.frame() {
        time += 16
        render(time * 1_000_000L).close()
    }

    private fun ImageComposeScene.row(y: Int) = render(time * 1_000_000L).use { image ->
        Bitmap.makeFromImage(image).use { pixels -> List(280) { x -> Color(pixels.getColor(x, y)) } }
    }

    @Test
    fun oneUnbrokenLensLightsThePressedChildAndStopsMovingWhenMotionIsDisabled() {
        val actions = listOf(GlassButtonAction(1, "Save") {}, GlassButtonAction(2, "Send") {})
        scene(actions).use { scene ->
            repeat(3) { scene.frame() }
            val (left, right) = scene.buttons().map { it.boundsInRoot }
            assertEquals(listOf(GlassBackend.SkSL), reports)
            val a = left.center.x.toInt()
            val b = right.center.x.toInt()
            val y = left.top.toInt() + 8
            val idle = scene.row(y)
            // Individual capsules would leave a dark notch or another rim at this join.
            assertTrue((a..b).all { idle[it] == idle[a] })
            scene.sendPointerEvent(PointerEventType.Press, right.center, type = PointerType.Touch)
            repeat(18) { scene.frame() }
            val held = scene.row(y)
            assertTrue(held[b].red > held[a].red + 0.02f)
            assertEquals(idle.first(), held.first())
            assertEquals(left, scene.buttons().first().boundsInRoot)
            preferences = GlassPreferences(reducedMotion = true, forceFallback = true)
            repeat(3) { scene.frame() }
            assertEquals(GlassBackend.Compose, reports.last())
            val still = scene.row(y)
            assertTrue(still[b].red < still[a].red)
            assertFalse(scene.hasInvalidations())
            scene.sendPointerEvent(PointerEventType.Release, right.center, type = PointerType.Touch)
            repeat(3) { scene.frame() }
            assertEquals(scene.row(y)[a], scene.row(y)[b])
            assertFalse(scene.hasInvalidations())
        }
    }

    @Test
    fun verticalRevealUncoversTheWordWithoutReflowAndReducedMotionClosesItImmediately() {
        val icon = GlassButtonAction(
            1, "Add guest", icon = { Box(Modifier.size(20.dp).background(Color.Black)) }, revealLabel = true,
        ) {}
        scene(listOf(icon, icon.copy(key = 2, label = "Remove guest")), Orientation.Vertical).use { scene ->
            repeat(3) { scene.frame() }
            val idle = scene.buttons().first().boundsInRoot
            assertEquals(48f, idle.width)
            scene.sendPointerEvent(PointerEventType.Move, idle.center, type = PointerType.Mouse)
            repeat(9) { scene.frame() }
            val mid = scene.buttons().first().boundsInRoot
            repeat(20) { scene.frame() }
            val held = scene.buttons().first().boundsInRoot
            assertTrue(mid.width > idle.width && mid.width < held.width, "$idle, $mid, $held")
            assertEquals(idle.height, mid.height)
            assertEquals(idle.height, held.height)
            preferences = GlassPreferences(reducedMotion = true)
            scene.frame()
            scene.sendPointerEvent(PointerEventType.Move, Offset.Zero, type = PointerType.Mouse)
            repeat(3) { scene.frame() }
            assertEquals(idle, scene.buttons().first().boundsInRoot)
            assertFalse(scene.hasInvalidations())
        }
    }

    @Test
    fun translatedLabelsWrapAndKeepContrastAndFocusOnOpaqueAndForcedFallback() {
        val label = "Änderungen für später speichern"
        val actions = listOf(GlassButtonAction(1, label) {}, GlassButtonAction(2, "Zurück", enabled = false) {})
        preferences = GlassPreferences(forceFallback = true, reducedMotion = true)
        scene(actions, Orientation.Vertical, 1.5f).use { scene ->
            repeat(3) { scene.frame() }
            val first = scene.buttons().first()
            assertEquals(label, first.config[SemanticsProperties.Text].single().text)
            assertTrue(first.boundsInRoot.width <= 240f && first.boundsInRoot.height > 64f)
            fun checkContrast() {
                assertEquals(GlassBackend.Compose, reports.last())
                for (button in scene.buttons()) {
                    val bounds = button.boundsInRoot
                    val paper = scene.row(bounds.top.toInt() + 8)[bounds.center.x.toInt()].luminance()
                    val ink = (bounds.top.toInt() + 10 until bounds.bottom.toInt() - 10 step 3).minOf { y ->
                        scene.row(y).subList(bounds.left.toInt() + 12, bounds.right.toInt() - 12)
                            .minOf { it.luminance() }
                    }
                    val ratio = (paper + 0.05f) / (ink + 0.05f)
                    assertTrue(ratio >= 4.5f, "Measured contrast $ratio")
                }
            }
            checkContrast()
            preferences = GlassPreferences(reducedTransparency = true, reducedMotion = true)
            repeat(2) { scene.frame() }
            checkContrast()
            assertTrue(first.config[SemanticsActions.RequestFocus].action!!.invoke())
            repeat(2) { scene.frame() }
            val ring = scene.row(first.boundsInRoot.center.y.toInt())[first.boundsInRoot.left.toInt() + 3]
            assertTrue(ring.blue > ring.red + 0.4f)
        }
    }
}
