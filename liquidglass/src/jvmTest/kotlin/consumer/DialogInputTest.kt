package consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Press
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Release
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.use
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.mejdi14.liquidglass.GlassButton
import com.mejdi14.liquidglass.GlassDialog
import com.mejdi14.liquidglass.GlassDialogDismissReason
import com.mejdi14.liquidglass.GlassInput
import com.mejdi14.liquidglass.GlassOverlayHost
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class DialogInputTest {
    private var visible by mutableStateOf(false)
    private var confirmEnabled by mutableStateOf(true)
    private val dismissals = mutableListOf<GlassDialogDismissReason>()
    private var confirmations = 0
    private var outsideClicks = 0
    private var time = 0L
    private val city = TextFieldState()
    private val focus = FocusRequester()
    private val navigation = object : NavigationEventDispatcherOwner {
        override val navigationEventDispatcher = NavigationEventDispatcher()
    }

    @AfterTest
    fun dispose() = navigation.navigationEventDispatcher.dispose()

    private fun withDialog(
        alert: Boolean = false,
        acceptDismissal: Boolean = true,
        afterEditor: @Composable () -> Unit = {},
        test: ImageComposeScene.() -> Unit,
    ) {
        ImageComposeScene(580, 480) {
            CompositionLocalProvider(
                LocalNavigationEventDispatcherOwner provides navigation,
                LocalGlassPreferences provides GlassPreferences(reducedMotion = true, forceFallback = true),
            ) {
                GlassOverlayHost {
                    Box(Modifier.fillMaxSize()) {
                        GlassButton({ visible = true }) { BasicText("Open") }
                        GlassButton({ outsideClicks++ }, Modifier.align(Alignment.BottomEnd)) { BasicText("Outside") }
                        GlassDialog(
                            visible = visible,
                            onDismissRequest = {
                                dismissals.add(it)
                                if (acceptDismissal) visible = false
                            },
                            title = if (alert) "Delete trip?" else "Edit trip",
                            cancelLabel = "Cancel",
                            confirmLabel = if (alert) "Delete" else "Save",
                            onConfirm = {
                                confirmations++
                                visible = false
                            },
                            alert = alert,
                            destructive = alert,
                            confirmEnabled = confirmEnabled,
                            initialFocus = if (alert) null else focus,
                        ) {
                            if (alert) BasicText("This cannot be undone.")
                            else Column {
                                GlassInput(city, "City", Modifier.focusRequester(focus))
                                afterEditor()
                            }
                        }
                    }
                }
            }
        }.use { scene ->
            scene.settle()
            scene.test()
        }
    }

    private fun ImageComposeScene.settle() {
        repeat(5) {
            time += 16
            render(time * 1_000_000L).close()
        }
    }

    private fun ImageComposeScene.nodes() = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
    private fun ImageComposeScene.panel() = nodes().single { SemanticsProperties.IsDialog in it.config }
    private fun ImageComposeScene.editor() = nodes().single { SemanticsProperties.EditableText in it.config }
    private fun ImageComposeScene.node(label: String) = nodes().single {
        it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == label
    }

    private fun ImageComposeScene.assertFocused(label: String) {
        assertTrue(node(label).config[SemanticsProperties.Focused], label)
    }

    private fun ImageComposeScene.assertClosed() {
        assertTrue(nodes().none { SemanticsProperties.IsDialog in it.config || SemanticsActions.Dismiss in it.config })
    }

    private fun ImageComposeScene.key(key: Key, shift: Boolean = false) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, isShiftPressed = shift))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, isShiftPressed = shift))
        settle()
    }

    private fun ImageComposeScene.openFrom(label: String = "Open") {
        assertTrue(node(label).config[SemanticsActions.RequestFocus].action!!.invoke())
        settle()
        assertFocused(label)
        key(Key.Enter)
    }

    private fun ImageComposeScene.tap(point: Offset, type: PointerType = PointerType.Mouse) {
        sendPointerEvent(Press, point, timeMillis = time, type = type)
        settle()
        sendPointerEvent(Release, point, timeMillis = time, type = type)
        settle()
    }

    @Test
    fun alertAnnouncesItsTitleAndDefaultsToCancelEvenForKeyboardActivation() = withDialog(alert = true) {
        openFrom()
        val config = panel().config
        assertEquals("Delete trip?", config[SemanticsProperties.PaneTitle])
        assertEquals(LiveRegionMode.Assertive, config[SemanticsProperties.LiveRegion])
        assertFocused("Cancel")
        key(Key.Enter)
        assertClosed()
        assertFocused("Open")
        assertEquals(listOf(GlassDialogDismissReason.Cancel), dismissals)
        assertEquals(0, confirmations)
    }

    @Test
    fun alertBlocksOutsideTouchesAndRequiresEnabledExplicitConfirmation() = withDialog(alert = true) {
        val outside = node("Outside").boundsInRoot.center
        confirmEnabled = false
        openFrom()
        tap(outside, PointerType.Touch)
        assertEquals(0, outsideClicks)
        assertTrue(SemanticsProperties.Disabled in node("Delete").config)
        tap(node("Delete").boundsInRoot.center)
        assertEquals(0, confirmations)
        confirmEnabled = true
        settle()
        tap(node("Delete").boundsInRoot.center)
        assertClosed()
        assertEquals(1, confirmations)
        assertTrue(dismissals.isEmpty())
    }

    @Test
    fun modalOutsideTouchDismissesOnceWithoutReachingTheUnderlyingButton() = withDialog {
        val outside = node("Outside").boundsInRoot.center
        openFrom()
        tap(node("Edit trip").boundsInRoot.center)
        assertTrue(dismissals.isEmpty())
        tap(outside, PointerType.Touch)
        assertClosed()
        assertEquals(0, outsideClicks)
        tap(outside, PointerType.Touch)
        assertEquals(1, outsideClicks)
        assertEquals(listOf(GlassDialogDismissReason.Outside), dismissals)
        assertEquals(0, confirmations)
    }

    @Test
    fun initialEditorCanEditAndTabWrapsInsideTheFormInBothDirections() = withDialog {
        openFrom()
        assertTrue(editor().config[SemanticsProperties.Focused])
        assertTrue(editor().config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("Tunis")))
        settle()
        assertEquals("Tunis", city.text.toString())
        for (shift in listOf(false, true)) {
            key(Key.Tab, shift)
            assertFocused(if (shift) "Save" else "Cancel")
            key(Key.Tab, shift)
            assertFocused(if (shift) "Cancel" else "Save")
            key(Key.Tab, shift)
            assertTrue(editor().config[SemanticsProperties.Focused])
        }
        assertTrue(dismissals.isEmpty())
        assertEquals(0, confirmations)
    }

    @Test
    fun escapeAndBackFromEditorRestoreTheTriggerWithoutSubmitting() = withDialog {
        for (dismissKey in listOf(Key.Escape, Key.Back)) {
            openFrom()
            assertTrue(editor().config[SemanticsProperties.Focused])
            key(dismissKey)
            assertClosed()
            assertFocused("Open")
        }
        assertEquals(listOf(GlassDialogDismissReason.Escape, GlassDialogDismissReason.Back), dismissals)
        assertEquals(0, confirmations)
    }

    @Test
    fun accessibilityDismissalCanBeRejectedByTheCaller() = withDialog(acceptDismissal = false) {
        openFrom()
        assertTrue(panel().config[SemanticsActions.Dismiss].action!!.invoke())
        settle()
        assertTrue(editor().config[SemanticsProperties.Focused])
        visible = false
        settle()
        assertClosed()
        assertFocused("Open")
        assertEquals(listOf(GlassDialogDismissReason.Accessibility), dismissals)
        assertEquals(0, confirmations)
    }

    @Test
    fun backgroundCannotTakeFocusAndKeyRepeatDismissesOnce() = withDialog(alert = true) {
        openFrom()
        assertFalse(node("Outside").config[SemanticsActions.RequestFocus].action!!.invoke())
        key(Key.Tab, shift = true)
        assertFocused("Delete")
        key(Key.Tab)
        assertFocused("Cancel")
        repeat(3) { sendKeyEvent(KeyEvent(Key.Period, KeyEventType.KeyDown, isMetaPressed = true)) }
        sendKeyEvent(KeyEvent(Key.Period, KeyEventType.KeyUp, isMetaPressed = true))
        settle()
        assertClosed()
        assertEquals(listOf(GlassDialogDismissReason.Escape), dismissals)
        assertEquals(0, confirmations)
    }

    @Test
    fun disablingTheFocusedActionFallsBackToCancelAndKeepsEscapeAvailable() = withDialog(alert = true) {
        openFrom()
        key(Key.Tab)
        assertFocused("Delete")
        confirmEnabled = false
        settle()
        assertFocused("Cancel")
        key(Key.Tab)
        assertFocused("Cancel")
        key(Key.Escape)
        assertClosed()
        assertEquals(0, confirmations)
    }

    @Test
    fun dispatcherBackOnlyDismissesTheTopDialogAndRestoresEachOpener() {
        val input = DirectNavigationEventInput()
        navigation.navigationEventDispatcher.addInput(input)
        var nested by mutableStateOf(false)
        val nestedDismissals = mutableListOf<GlassDialogDismissReason>()
        withDialog(afterEditor = {
            GlassButton({ nested = true }) { BasicText("Remove") }
            GlassDialog(
                visible = nested,
                onDismissRequest = {
                    nestedDismissals.add(it)
                    nested = false
                },
                title = "Remove city?",
                cancelLabel = "Keep",
                confirmLabel = "Erase",
                onConfirm = { confirmations++ },
                alert = true,
            )
        }) {
            openFrom()
            openFrom("Remove")
            assertFocused("Keep")
            input.backCancelled()
            settle()
            assertTrue(nestedDismissals.isEmpty())
            assertFocused("Keep")
            input.backCompleted()
            settle()
            assertEquals(listOf(GlassDialogDismissReason.Back), nestedDismissals)
            assertTrue(dismissals.isEmpty())
            assertFocused("Remove")
            input.backCompleted()
            settle()
            assertClosed()
            assertFocused("Open")
            assertEquals(listOf(GlassDialogDismissReason.Back), dismissals)
            assertEquals(0, confirmations)
        }
    }
}
