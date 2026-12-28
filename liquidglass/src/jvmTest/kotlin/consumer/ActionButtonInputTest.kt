package consumer

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassActionAttempt
import com.mejdi14.liquidglass.GlassActionButton
import com.mejdi14.liquidglass.GlassActionLabels
import com.mejdi14.liquidglass.GlassActionState
import com.mejdi14.liquidglass.GlassActionStatus
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class ActionButtonInputTest {
    private val labels = GlassActionLabels("Send", "Sending", "Sent", "Try again")
    private val state = GlassActionState()
    private val attempts = mutableListOf<GlassActionAttempt>()

    private fun ImageComposeScene.frame(ms: Long, label: String, enabled: Boolean): SemanticsNode {
        render(ms * 1_000_000L).close()
        val button = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).single {
            SemanticsActions.OnClick in it.config || SemanticsProperties.Text in it.config ||
                SemanticsProperties.ContentDescription in it.config || SemanticsProperties.StateDescription in it.config ||
                SemanticsProperties.LiveRegion in it.config
        }
        val config = button.config
        assertEquals(Role.Button, config[SemanticsProperties.Role])
        assertEquals(LiveRegionMode.Polite, config[SemanticsProperties.LiveRegion])
        assertEquals(label, config[SemanticsProperties.Text].single().text)
        assertFalse(SemanticsProperties.ContentDescription in config)
        assertFalse(SemanticsProperties.StateDescription in config)
        assertEquals(!enabled, SemanticsProperties.Disabled in config)
        return button
    }

    @Test
    fun doubleClickBeforeRecompositionStartsOneActionAndSuccessRequiresReset() {
        for (reduced in listOf(false, true)) {
            val action = GlassActionState()
            val starts = mutableListOf<GlassActionAttempt>()
            ImageComposeScene(280, 100) {
                CompositionLocalProvider(LocalGlassPreferences provides GlassPreferences(reducedMotion = reduced)) {
                    GlassActionButton(action, labels, {
                        assertEquals(GlassActionStatus.Pending, action.status)
                        starts.add(it)
                    })
                }
            }.use { scene ->
                val idle = scene.frame(0, labels.idle, enabled = true)
                val bounds = idle.boundsInRoot
                assertTrue(bounds.width >= 48f && bounds.height >= 48f)
                fun click() {
                    scene.sendPointerEvent(PointerEventType.Press, bounds.center)
                    scene.sendPointerEvent(PointerEventType.Release, bounds.center)
                }
                repeat(2) { click() }
                assertEquals(1, starts.size)
                val pending = scene.frame(16, labels.pending, enabled = false)
                click()
                val _ = pending.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
                starts.single().succeed()
                val sent = scene.frame(32, labels.succeeded, enabled = false)
                click()
                val _ = sent.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
                scene.frame(800, labels.succeeded, enabled = false)
                assertEquals(1, starts.size)
                action.reset()
                val reset = scene.frame(816, labels.idle, enabled = true)
                assertTrue(reset.config[SemanticsActions.OnClick].action!!.invoke())
                assertEquals(2, starts.size)
            }
        }
    }

    @Test
    fun keyboardActivationAndRetryIgnoreRepeatedKeyDown() {
        ImageComposeScene(280, 100) {
            GlassActionButton(state, labels, { attempts.add(it) })
        }.use { scene ->
            fun activate(ms: Long, label: String, key: Key) {
                val button = scene.frame(ms, label, enabled = true)
                assertTrue(button.config[SemanticsActions.RequestFocus].action!!.invoke())
                assertTrue(scene.frame(ms + 16, label, enabled = true).config[SemanticsProperties.Focused])
                val before = attempts.size
                repeat(2) { scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown)) }
                assertEquals(before, attempts.size)
                scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
                assertEquals(before + 1, attempts.size)
                scene.frame(ms + 32, labels.pending, enabled = false)
            }
            activate(0, labels.idle, Key.Enter)
            attempts.single().fail()
            activate(48, labels.failed, Key.Spacebar)
            attempts.last().succeed()
            scene.frame(96, labels.succeeded, enabled = false)
            assertEquals(2, attempts.size)
        }
    }

    @Test
    fun interruptedTouchDoesNotActivateADisabledOrReplacementAction() {
        var enabled by mutableStateOf(true)
        var current by mutableStateOf(state)
        ImageComposeScene(280, 100) {
            GlassActionButton(current, labels, { attempts.add(it) }, enabled = enabled)
        }.use { scene ->
            val center = scene.frame(0, labels.idle, enabled = true).boundsInRoot.center
            fun touch(event: PointerEventType) = scene.sendPointerEvent(event, center, type = PointerType.Touch)
            touch(PointerEventType.Press)
            scene.frame(16, labels.idle, enabled = true)
            enabled = false
            val disabled = scene.frame(32, labels.idle, enabled = false)
            touch(PointerEventType.Release)
            touch(PointerEventType.Press)
            touch(PointerEventType.Release)
            val _ = disabled.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
            assertTrue(attempts.isEmpty())
            enabled = true
            scene.frame(48, labels.idle, enabled = true)
            touch(PointerEventType.Press)
            scene.frame(64, labels.idle, enabled = true)
            current = GlassActionState()
            scene.frame(80, labels.idle, enabled = true)
            touch(PointerEventType.Release)
            scene.frame(96, labels.idle, enabled = true)
            assertTrue(attempts.isEmpty())
            touch(PointerEventType.Press)
            touch(PointerEventType.Release)
            assertEquals(1, attempts.size)
            assertEquals(GlassActionStatus.Pending, current.status)
            assertEquals(GlassActionStatus.Idle, state.status)
        }
    }

    @Test
    fun longRtlStatusWrapsWithoutOverflowAtLargeFontScaleInReducedMotionFallback() {
        val localized = GlassActionLabels(
            "تأكيد", "جار تأكيد حجز الرحلة القادمة", "تم الحجز", "تعذر الحجز، حاول مرة أخرى",
        )
        ImageComposeScene(220, 520, Density(1f, 1.6f)) {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalGlassPreferences provides GlassPreferences(reducedMotion = true, forceFallback = true),
            ) {
                GlassActionButton(state, localized, { attempts.add(it) }, Modifier.width(220.dp))
            }
        }.use { scene ->
            fun wrappedStatus(ms: Long, label: String, enabled: Boolean) {
                val button = scene.frame(ms, label, enabled)
                val layouts = mutableListOf<TextLayoutResult>()
                assertTrue(button.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
                val layout = layouts.single()
                assertTrue(layout.lineCount > 1)
                assertFalse(layout.hasVisualOverflow)
                assertTrue(button.boundsInRoot.height >= layout.size.height)
            }
            val idle = scene.frame(0, localized.idle, enabled = true)
            assertTrue(idle.config[SemanticsActions.OnClick].action!!.invoke())
            wrappedStatus(16, localized.pending, enabled = false)
            attempts.single().fail()
            wrappedStatus(32, localized.failed, enabled = true)
        }
    }
}
