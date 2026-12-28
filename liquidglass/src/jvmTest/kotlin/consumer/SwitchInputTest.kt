package consumer

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Move
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Press
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Release
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSwitch
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class SwitchInputTest {
    private var checked by mutableStateOf(false)
    private var enabled by mutableStateOf(true)
    private val requests = mutableListOf<Boolean>()
    private var time = 0L

    private fun update(value: Boolean) {
        requests.add(value)
        checked = value
    }

    private fun scene() = ImageComposeScene(120, 80) {
        GlassSwitch(checked, ::update, enabled = enabled)
    }

    private fun ImageComposeScene.frame(elapsed: Long = 16) {
        time += elapsed
        render(time * 1_000_000L).close()
    }

    private fun ImageComposeScene.switch(expected: Boolean) =
        semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).single {
            SemanticsActions.OnClick in it.config || SemanticsProperties.ToggleableState in it.config ||
                it.config.getOrNull(SemanticsProperties.Role) == Role.Switch
        }.also {
            assertEquals(Role.Switch, it.config[SemanticsProperties.Role])
            assertEquals(
                if (expected) ToggleableState.On else ToggleableState.Off,
                it.config[SemanticsProperties.ToggleableState],
            )
        }

    private fun ImageComposeScene.pointer(
        event: PointerEventType,
        x: Float,
        y: Float = 24f,
        type: PointerType = PointerType.Touch,
        elapsed: Long = 32,
    ) {
        sendPointerEvent(event, Offset(x, y), timeMillis = time + elapsed, type = type)
        frame(elapsed)
    }

    @Test
    fun tapNearTargetEdgeAndRapidAccessibilityActionsEachToggleOnce() {
        scene().use { scene ->
            scene.frame()
            val bounds = scene.switch(false).boundsInRoot
            assertEquals(60f, bounds.width)
            assertEquals(48f, bounds.height)
            scene.pointer(Press, 30f, 2f)
            scene.pointer(Release, 30f, 2f)
            for (current in listOf(true, false, true)) {
                val node = scene.switch(current)
                assertEquals(bounds, node.boundsInRoot)
                assertTrue(node.config[SemanticsActions.OnClick].action!!.invoke())
                scene.frame()
            }
            scene.switch(false)
            assertEquals(listOf(true, false, true, false), requests)
        }
    }

    @Test
    fun mouseClickOnWrappedLabelAndEnterActivateOneNamedSwitch() {
        val label = "Recevoir les alertes de modification de votre réservation"
        ImageComposeScene(240, 460, Density(1f, 1.6f)) {
            GlassSwitch(checked, ::update, Modifier.width(240.dp)) { BasicText(label) }
        }.use { scene ->
            scene.frame()
            val node = scene.switch(false)
            assertEquals(label, node.config[SemanticsProperties.Text].single().text)
            assertTrue(node.boundsInRoot.height > 48f)
            val text = scene.semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = false)
                .single { SemanticsProperties.Text in it.config }.boundsInRoot
            scene.pointer(Press, text.center.x, text.center.y, PointerType.Mouse)
            scene.pointer(Release, text.center.x, text.center.y, PointerType.Mouse)
            assertTrue(scene.switch(true).config[SemanticsActions.RequestFocus].action!!.invoke())
            scene.frame()
            assertTrue(scene.switch(true).config[SemanticsProperties.Focused])
            repeat(2) { scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown)) }
            assertEquals(listOf(true), requests)
            scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp))
            scene.frame()
            scene.switch(false)
            assertEquals(listOf(true, false), requests)
        }
    }

    @Test
    fun onlyTheFastMouseDragCommitsBelowHalfTravel() {
        scene().use { scene ->
            scene.frame()
            // Same 12 dp path, below half of the 26 dp travel. Vary only the event clock.
            fun sweep(interval: Long) {
                scene.pointer(Press, 17f, type = PointerType.Mouse)
                for (x in 20..29 step 3) {
                    scene.pointer(Move, x.toFloat(), type = PointerType.Mouse, elapsed = interval)
                }
                scene.pointer(Release, 29f, type = PointerType.Mouse, elapsed = 1)
            }
            sweep(40)
            scene.switch(false)
            assertTrue(requests.isEmpty())
            scene.frame(600)
            sweep(4)
            scene.switch(true)
            assertEquals(listOf(true), requests)
        }
    }

    @Test
    fun touchReversalBeforeReleaseCancelsAndSlowFullTravelCommitsOnce() {
        scene().use { scene ->
            scene.frame()
            val bounds = scene.switch(false).boundsInRoot
            scene.pointer(Press, 17f)
            scene.pointer(Move, 38f, elapsed = 100)
            scene.pointer(Move, 43f, elapsed = 100)
            assertEquals(bounds, scene.switch(false).boundsInRoot)
            assertTrue(requests.isEmpty())
            scene.pointer(Move, 17f, elapsed = 100)
            scene.pointer(Release, 17f)
            scene.switch(false)
            assertTrue(requests.isEmpty())
            scene.pointer(Press, 17f)
            scene.pointer(Move, 38f, elapsed = 100)
            scene.pointer(Move, 43f, elapsed = 100)
            scene.pointer(Release, 43f)
            assertEquals(bounds, scene.switch(true).boundsInRoot)
            assertEquals(listOf(true), requests)
        }
    }

    @Test
    fun rtlDragsMirrorBothDirectionsInReducedMotionFallback() {
        ImageComposeScene(120, 80) {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalGlassPreferences provides GlassPreferences(reducedMotion = true, forceFallback = true),
            ) {
                GlassSwitch(checked, ::update)
            }
        }.use { scene ->
            scene.frame()
            scene.pointer(Press, 30f)
            scene.pointer(Move, 54f, elapsed = 100)
            scene.pointer(Release, 54f)
            scene.switch(false)
            assertTrue(requests.isEmpty())
            scene.pointer(Press, 43f)
            scene.pointer(Move, 17f, elapsed = 100)
            scene.pointer(Release, 17f)
            scene.switch(true)
            scene.pointer(Press, 17f)
            scene.pointer(Move, 43f, elapsed = 100)
            scene.pointer(Release, 43f)
            scene.switch(false)
            assertEquals(listOf(true, false), requests)
        }
    }

    @Test
    fun verticalGestureInsideTheTargetScrollsTheParentWithoutToggling() {
        val scroll = ScrollState(0)
        ImageComposeScene(120, 160) {
            Column(Modifier.verticalScroll(scroll)) {
                GlassSwitch(checked, ::update)
                Spacer(Modifier.height(400.dp))
            }
        }.use { scene ->
            scene.frame()
            scene.pointer(Press, 17f, 44f)
            scene.pointer(Move, 20f, 20f)
            scene.pointer(Move, 21f, 4f)
            assertTrue(scroll.value > 0)
            scene.pointer(Release, 21f, 4f)
            scene.switch(false)
            assertTrue(requests.isEmpty())
        }
    }

    @Test
    fun disablingMidDragCancelsAndReenablingRestoresSpaceActivation() {
        scene().use { scene ->
            scene.frame()
            scene.pointer(Press, 17f)
            scene.pointer(Move, 43f)
            enabled = false
            scene.frame()
            val disabled = scene.switch(false).config
            assertTrue(SemanticsProperties.Disabled in disabled)
            scene.pointer(Release, 43f)
            scene.pointer(Press, 17f)
            scene.pointer(Release, 17f)
            val _ = disabled.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
            scene.frame()
            assertTrue(requests.isEmpty())
            enabled = true
            scene.frame()
            assertTrue(scene.switch(false).config[SemanticsActions.RequestFocus].action!!.invoke())
            scene.frame()
            scene.sendKeyEvent(KeyEvent(Key.Spacebar, KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(Key.Spacebar, KeyEventType.KeyUp))
            scene.frame()
            scene.switch(true)
            assertEquals(listOf(true), requests)
        }
    }

    @Test
    fun declinedDragLeavesTheNextTapAndExternalChangesUnderCallerControl() {
        ImageComposeScene(120, 80) {
            GlassSwitch(checked, { requests.add(it) })
        }.use { scene ->
            scene.frame()
            scene.pointer(Press, 17f)
            scene.pointer(Move, 43f)
            scene.pointer(Release, 43f)
            scene.frame(600)
            scene.switch(false)
            assertEquals(listOf(true), requests)
            scene.pointer(Press, 17f)
            scene.pointer(Release, 17f)
            assertEquals(listOf(true, true), requests)
            scene.pointer(Press, 17f)
            scene.pointer(Move, 43f)
            checked = true
            scene.frame()
            scene.switch(true)
            scene.pointer(Move, 17f)
            scene.pointer(Release, 17f)
            scene.switch(true)
            checked = false
            scene.frame()
            scene.switch(false)
            assertEquals(listOf(true, true), requests)
        }
    }
}
