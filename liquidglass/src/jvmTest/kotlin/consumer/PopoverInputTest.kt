package consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Press
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Release
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.mejdi14.liquidglass.GlassButton
import com.mejdi14.liquidglass.GlassInput
import com.mejdi14.liquidglass.GlassOverlayHost
import com.mejdi14.liquidglass.GlassPopover
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class PopoverInputTest {
    private var expanded by mutableStateOf(false)
    private var enabled by mutableStateOf(true)
    private var mounted by mutableStateOf(true)
    private var requests = 0
    private var outsideClicks = 0
    private var time = 0L
    private val city = TextFieldState()
    private val navigation = object : NavigationEventDispatcherOwner {
        override val navigationEventDispatcher = NavigationEventDispatcher()
    }

    private fun scene(acceptDismiss: Boolean = true) = ImageComposeScene(480, 360) {
        CompositionLocalProvider(
            LocalNavigationEventDispatcherOwner provides navigation,
            LocalGlassPreferences provides GlassPreferences(reducedMotion = true, forceFallback = true),
        ) {
            GlassOverlayHost(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().padding(16.dp)) {
                    if (mounted) {
                        GlassPopover(
                            expanded = expanded,
                            onDismissRequest = {
                                requests++
                                if (acceptDismiss) expanded = false
                            },
                            trigger = {
                                GlassButton({ expanded = true }, enabled = enabled) { BasicText("Edit") }
                            },
                        ) {
                            GlassInput(city, "City", Modifier.padding(16.dp))
                        }
                    }
                    GlassButton({ outsideClicks++ }, Modifier.align(Alignment.BottomEnd)) {
                        BasicText("Outside")
                    }
                }
            }
        }
    }

    private fun ImageComposeScene.settle() {
        // Let the host place the panel and deliver focus after composition.
        repeat(3) {
            time += 16
            render(time * 1_000_000L).close()
        }
    }

    private fun ImageComposeScene.nodes() = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)

    private fun ImageComposeScene.button(text: String) = nodes().single {
        it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == text
    }

    private fun ImageComposeScene.editor() = nodes().single { SemanticsProperties.EditableText in it.config }

    private fun ImageComposeScene.assertClosed() {
        val remaining = nodes()
        assertTrue(remaining.none { SemanticsActions.Dismiss in it.config }, "Dismiss action still exposed")
        assertTrue(remaining.none { SemanticsProperties.EditableText in it.config }, "Editor still exposed")
    }

    private fun ImageComposeScene.tap(point: Offset, type: PointerType = PointerType.Mouse) {
        sendPointerEvent(Press, point, type = type)
        sendPointerEvent(Release, point, type = type)
        settle()
    }

    private fun ImageComposeScene.key(key: Key) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        settle()
    }

    @Test
    fun editingStaysInsideAndOutsideTouchDismissesOnDownWithoutClickThrough() {
        scene().use { scene ->
            scene.settle()
            val outside = scene.button("Outside").boundsInRoot.center
            scene.tap(scene.button("Edit").boundsInRoot.center)
            scene.tap(scene.editor().boundsInRoot.center)
            assertTrue(scene.editor().config[SemanticsProperties.Focused])
            assertTrue(scene.editor().config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("Tunis")))
            scene.settle()
            assertEquals("Tunis", city.text.toString())
            assertEquals(0, requests)

            scene.sendPointerEvent(Press, outside, type = PointerType.Touch)
            scene.settle()
            assertEquals(1, requests)
            scene.assertClosed()
            scene.sendPointerEvent(Release, outside, type = PointerType.Touch)
            scene.settle()
            assertEquals(0, outsideClicks)
            scene.tap(outside, PointerType.Touch)
            assertEquals(1, outsideClicks)
            assertEquals(1, requests)
        }
    }

    @Test
    fun escapeAndBackDismissFromTheEditorAndRestoreKeyboardActivation() {
        scene().use { scene ->
            scene.settle()
            assertTrue(scene.button("Edit").config[SemanticsActions.RequestFocus].action!!.invoke())
            scene.settle()
            for ((index, key) in listOf(Key.Escape, Key.Back).withIndex()) {
                scene.key(Key.Enter)
                assertTrue(scene.editor().config[SemanticsActions.RequestFocus].action!!.invoke())
                scene.settle()
                assertTrue(scene.editor().config[SemanticsProperties.Focused])
                scene.key(key)
                assertEquals(index + 1, requests)
                scene.assertClosed()
                assertTrue(scene.button("Edit").config[SemanticsProperties.Focused])
            }
        }
    }

    @Test
    fun navigationBackCancelsOrCompletesAndTabKeepsTheEditorInside() {
        val input = DirectNavigationEventInput()
        navigation.navigationEventDispatcher.addInput(input)
        scene().use { scene ->
            expanded = true
            scene.settle()
            scene.key(Key.Tab)
            assertTrue(scene.editor().config[SemanticsProperties.Focused])
            scene.key(Key.Tab)
            assertFalse(scene.button("Outside").config[SemanticsProperties.Focused])
            assertFalse(scene.button("Edit").config[SemanticsProperties.Focused])
            input.backCancelled()
            scene.settle()
            assertEquals(0, requests)
            input.backCompleted()
            scene.settle()
            assertEquals(1, requests)
            scene.assertClosed()
            assertTrue(scene.button("Edit").config[SemanticsProperties.Focused])
        }
        navigation.navigationEventDispatcher.dispose()
    }

    @Test
    fun accessibleDismissRequestsOnceAndTheCallerControlsVisibility() {
        scene(acceptDismiss = false).use { scene ->
            scene.settle()
            assertTrue(scene.button("Edit").config[SemanticsActions.OnClick].action!!.invoke())
            scene.settle()
            val panel = scene.nodes().single { SemanticsActions.Dismiss in it.config }
            assertTrue(panel.config[SemanticsActions.Dismiss].action!!.invoke())
            scene.settle()
            assertEquals(1, requests)
            assertTrue(scene.editor().config[SemanticsProperties.IsEditable])
            expanded = false
            scene.settle()
            scene.assertClosed()
            assertEquals(1, requests)
        }
    }

    @Test
    fun disabledTriggerStaysClosedAndUnmountingAnOpenAnchorReleasesTheHost() {
        enabled = false
        scene().use { scene ->
            scene.settle()
            assertTrue(SemanticsProperties.Disabled in scene.button("Edit").config)
            scene.tap(scene.button("Edit").boundsInRoot.center)
            assertFalse(expanded)
            scene.assertClosed()
            enabled = true
            scene.settle()
            scene.tap(scene.button("Edit").boundsInRoot.center, PointerType.Touch)
            assertTrue(scene.editor().config[SemanticsProperties.IsEditable])
            mounted = false
            scene.settle()
            scene.assertClosed()
            scene.tap(scene.button("Outside").boundsInRoot.center)
            assertEquals(1, outsideClicks)
            assertEquals(0, requests)
        }
    }
}
