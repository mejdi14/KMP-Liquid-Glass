package consumer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassButton
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class ButtonInputTest {
    private val source = MutableInteractionSource()
    private val events = mutableListOf<Interaction>()
    private var clicks = 0

    @Composable
    private fun RecordInteractions() {
        LaunchedEffect(source) { source.interactions.collect { events.add(it) } }
    }

    private fun ImageComposeScene.button() =
        semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
            .single { SemanticsActions.OnClick in it.config }
            .also { assertEquals(Role.Button, it.config[SemanticsProperties.Role]) }

    private fun ImageComposeScene.frame(ms: Long) = render(ms * 1_000_000L).close()

    @Test
    fun keyboardFocusAndActivationNeedNoHoverEvenInReducedMotionFallback() {
        val label = "تأكيد حجز الرحلة القادمة"
        ImageComposeScene(180, 400, Density(1f, 1.6f)) {
            RecordInteractions()
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalGlassPreferences provides GlassPreferences(reducedMotion = true, forceFallback = true),
            ) {
                GlassButton({ clicks++ }, Modifier.width(180.dp), interactionSource = source) {
                    BasicText(label, style = TextStyle(fontSize = 16.sp))
                }
            }
        }.use { scene ->
            scene.frame(0)
            val button = scene.button()
            assertEquals(label, button.config[SemanticsProperties.Text].single().text)
            assertTrue(button.boundsInRoot.height > 60f, "Wrapped label grows the button")
            assertTrue(button.config[SemanticsActions.RequestFocus].action!!.invoke())
            scene.frame(16)
            assertTrue(scene.button().config[SemanticsProperties.Focused])
            assertTrue(events.any { it is FocusInteraction.Focus })
            for ((index, key) in listOf(Key.Enter, Key.Spacebar).withIndex()) {
                repeat(2) { scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown)) }
                assertEquals(index, clicks)
                scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
                assertEquals(index + 1, clicks)
            }
            scene.frame(32)
            assertFalse(events.any { it is HoverInteraction })
        }
    }

    @Test
    fun mouseHoverAndClickExposeOneNamedIconTarget() {
        ImageComposeScene(220, 100) {
            RecordInteractions()
            GlassButton({ clicks++ }, interactionSource = source, contentDescription = "Record") {
                Canvas(Modifier.size(16.dp)) { drawCircle(Color.Red) }
            }
        }.use { scene ->
            scene.frame(0)
            val button = scene.button()
            val bounds = button.boundsInRoot
            assertTrue(bounds.width >= 48f && bounds.height >= 48f)
            assertEquals(listOf("Record"), button.config[SemanticsProperties.ContentDescription])
            scene.sendPointerEvent(PointerEventType.Move, bounds.center)
            scene.frame(16)
            val enter = events.filterIsInstance<HoverInteraction.Enter>().single()
            assertFalse(events.any { it is PressInteraction })
            scene.sendPointerEvent(PointerEventType.Press, bounds.center)
            scene.sendPointerEvent(PointerEventType.Release, bounds.center)
            scene.sendPointerEvent(PointerEventType.Move, Offset(210f, 90f))
            scene.frame(32)
            assertSame(enter, events.filterIsInstance<HoverInteraction.Exit>().single().enter)
            assertEquals(1, clicks)
        }
    }

    @Test
    fun touchRepressUsesNewPositionAndDisableCancelsOnlyTheLivePress() {
        var enabled by mutableStateOf(true)
        ImageComposeScene(200, 80) {
            RecordInteractions()
            GlassButton({ clicks++ }, Modifier.width(160.dp), enabled, interactionSource = source) {
                BasicText("Next")
            }
        }.use { scene ->
            scene.frame(0)
            val bounds = scene.button().boundsInRoot
            val left = bounds.center - Offset(48f, 0f)
            val right = bounds.center + Offset(48f, 0f)
            scene.sendPointerEvent(PointerEventType.Press, left, type = PointerType.Touch)
            scene.frame(16)
            scene.sendPointerEvent(PointerEventType.Release, left, type = PointerType.Touch)
            assertEquals(1, clicks)
            scene.sendPointerEvent(PointerEventType.Press, right, type = PointerType.Touch)
            scene.frame(32)
            val presses = events.filterIsInstance<PressInteraction.Press>()
            assertEquals(listOf(left, right).map { it - bounds.topLeft }, presses.map { it.pressPosition })
            assertSame(presses.first(), events.filterIsInstance<PressInteraction.Release>().single().press)
            assertEquals(bounds, scene.button().boundsInRoot)
            enabled = false
            scene.frame(48)
            scene.frame(64)
            val disabled = scene.button().config
            assertTrue(SemanticsProperties.Disabled in disabled)
            val _ = disabled[SemanticsActions.OnClick].action?.invoke()
            assertEquals(1, clicks)
            assertSame(presses.last(), events.filterIsInstance<PressInteraction.Cancel>().single().press)
            scene.sendPointerEvent(PointerEventType.Release, right, type = PointerType.Touch)
            scene.sendPointerEvent(PointerEventType.Press, left, type = PointerType.Touch)
            scene.sendPointerEvent(PointerEventType.Release, left, type = PointerType.Touch)
            scene.frame(80)
            assertEquals(1, clicks)
            assertEquals(2, events.filterIsInstance<PressInteraction.Press>().size)
            enabled = true
            scene.frame(96)
            scene.sendPointerEvent(PointerEventType.Press, right, type = PointerType.Touch)
            scene.sendPointerEvent(PointerEventType.Release, right, type = PointerType.Touch)
            assertEquals(2, clicks)
        }
    }

    @Test
    fun replacingTheSourceCannotTransferAnUnfinishedGesture() {
        var current by mutableStateOf(source)
        ImageComposeScene(160, 80) {
            RecordInteractions()
            GlassButton({ clicks++ }, interactionSource = current) { BasicText("Send") }
        }.use { scene ->
            scene.frame(0)
            val center = scene.button().boundsInRoot.center
            scene.sendPointerEvent(PointerEventType.Press, center, type = PointerType.Touch)
            scene.frame(16)
            current = MutableInteractionSource()
            scene.frame(32)
            scene.sendPointerEvent(PointerEventType.Release, center, type = PointerType.Touch)
            scene.frame(48)
            assertEquals(0, clicks)
            assertSame(
                events.filterIsInstance<PressInteraction.Press>().single(),
                events.filterIsInstance<PressInteraction.Cancel>().single().press,
            )
            scene.sendPointerEvent(PointerEventType.Press, center, type = PointerType.Touch)
            scene.sendPointerEvent(PointerEventType.Release, center, type = PointerType.Touch)
            assertEquals(1, clicks)
        }
    }

    @Test
    fun parentScrollTakesOverInsideButtonBoundsAndCancelsActivation() {
        val scroll = ScrollState(0)
        ImageComposeScene(200, 160) {
            RecordInteractions()
            Column(Modifier.verticalScroll(scroll)) {
                GlassButton({ clicks++ }, Modifier.size(160.dp, 100.dp), interactionSource = source) {
                    BasicText("Open")
                }
                Spacer(Modifier.height(400.dp))
            }
        }.use { scene ->
            scene.frame(0)
            fun touch(event: PointerEventType, y: Float, time: Long) {
                scene.sendPointerEvent(event, Offset(80f, y), timeMillis = time, type = PointerType.Touch)
                scene.frame(time)
            }
            touch(PointerEventType.Press, 85f, 16)
            val press = events.filterIsInstance<PressInteraction.Press>().single()
            touch(PointerEventType.Move, 55f, 48)
            touch(PointerEventType.Move, 30f, 80)
            assertTrue(scroll.value > 0)
            assertSame(press, events.filterIsInstance<PressInteraction.Cancel>().single().press)
            touch(PointerEventType.Release, 30f, 112)
            assertFalse(events.any { it is PressInteraction.Release })
            assertEquals(0, clicks)
        }
    }

    @Test
    fun overlappingOutgoingAndIncomingLabelsHaveOnlyOneAccessibleName() {
        var saving by mutableStateOf(false)
        ImageComposeScene(200, 80) {
            GlassButton({ saving = true }, contentDescription = if (saving) "Saving" else "Save") {
                Box {
                    BasicText("Save")
                    if (saving) BasicText("Saving")
                }
            }
        }.use { scene ->
            scene.frame(0)
            val idle = scene.button().config
            assertEquals(listOf("Save"), idle[SemanticsProperties.ContentDescription])
            assertTrue(idle[SemanticsActions.OnClick].action!!.invoke())
            scene.frame(16)
            val transition = scene.button().config
            assertEquals(listOf("Saving"), transition[SemanticsProperties.ContentDescription])
            assertFalse(SemanticsProperties.Text in transition)
        }
    }
}
